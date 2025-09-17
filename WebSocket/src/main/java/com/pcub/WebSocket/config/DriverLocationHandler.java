package com.pcub.WebSocket.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcub.WebSocket.dtos.DriverLocationUpdateDTO;
import com.pcub.WebSocket.service.DriverLocationService;
import com.pcub.WebSocket.service.RideSessionService;
import com.pcub.WebSocket.utils.JwtUtil;
import lombok.extern.log4j.Log4j2;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Arrays;

@Component
@Log4j2
public class DriverLocationHandler extends TextWebSocketHandler {

    private final DriverLocationService driverLocationService;
    private final RideSessionService rideSessionService;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DriverLocationHandler(DriverLocationService driverLocationService,
                                 RideSessionService rideSessionService,
                                 JwtUtil jwtUtil,
                                 StringRedisTemplate redisTemplate) {
        this.driverLocationService = driverLocationService;
        this.rideSessionService = rideSessionService;
        this.jwtUtil = jwtUtil;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = getTokenFromQuery(session);
        if (token == null || !jwtUtil.validateToken(token)) {
            session.close();
            return;
        }
        String driverId = jwtUtil.getIdFromToken(token);
        session.getAttributes().put("driverId", driverId);

        redisTemplate.opsForValue().set("driver:socket:" + driverId, session.getId());
        rideSessionService.registerDriverSession(driverId, session);
        String rideId = rideSessionService.getRideIdForDriver(driverId);
        if (rideId != null) {
            // Re-link in local memory (in-memory map)
            rideSessionService.linkDriverToRide(driverId, rideId);
            log.info("🔄 Re-linked driver {} to ride {} on reconnect", driverId, rideId);
        }

        log.info("✅ Driver {} connected", driverId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String driverId = (String) session.getAttributes().get("driverId");
        if (driverId == null) return;

        JsonNode node = objectMapper.readTree(message.getPayload());
        if (!node.has("type")) {
            log.warn("⚠️ Missing 'type' field in message: {}", message.getPayload());
            return;
        }

        String type = node.get("type").asText();

        switch (type) {
            case "LOCATION_UPDATE" -> {
                if (node.has("lat") && node.has("lon")) {
                    double lat = node.get("lat").asDouble();
                    double lon = node.get("lon").asDouble();
                    DriverLocationUpdateDTO dto = new DriverLocationUpdateDTO(lat, lon);

                    driverLocationService.updateDriverLocation(driverId, dto);

                    String rideId = rideSessionService.getRideIdForDriver(driverId);
                    if (rideId != null) {
                        rideSessionService.pushLocationToUser(rideId, dto);
                        log.info("🔄 Pushed driver {} location to user for ride {}", driverId, rideId);
                    }
                } else {
                    log.warn("⚠️ LOCATION_UPDATE missing lat/lon: {}", message.getPayload());
                }
            }
            case "CHAT_MESSAGE" -> {
                // Accept either "message" or "text"
                if (node.has("rideId")) {
                    String rideId = node.get("rideId").asText();
                    String chatMessage = node.has("message") ? node.get("message").asText()
                            : node.has("text") ? node.get("text").asText()
                            : "";

                    if (!chatMessage.isEmpty()) {
                        rideSessionService.handleChatMessage(rideId, "DRIVER", chatMessage);
                        log.info("💬 Driver {} sent chat for ride {}: {}", driverId, rideId, chatMessage);
                    } else {
                        log.warn("⚠️ CHAT_MESSAGE empty for ride {}", rideId);
                    }
                } else {
                    log.warn("⚠️ CHAT_MESSAGE missing rideId: {}", message.getPayload());
                }
            }
            default -> log.warn("⚠️ Unknown message type: {}", type);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String driverId = (String) session.getAttributes().get("driverId");
        if (driverId != null) {
            redisTemplate.delete("driver:socket:" + driverId);
            rideSessionService.removeDriverSession(driverId);
            log.info("❌ Driver {} disconnected", driverId);
        }
    }

    private String getTokenFromQuery(WebSocketSession session) {
        String query = session.getUri().getQuery();
        return Arrays.stream(query.split("&"))
                .filter(p -> p.startsWith("token="))
                .map(p -> p.split("=")[1])
                .findFirst().orElse(null);
    }
}
