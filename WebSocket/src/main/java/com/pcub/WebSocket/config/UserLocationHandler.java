package com.pcub.WebSocket.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
public class UserLocationHandler extends TextWebSocketHandler {

    private final RideSessionService rideSessionService;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public UserLocationHandler(RideSessionService rideSessionService,
                               JwtUtil jwtUtil,
                               StringRedisTemplate redisTemplate) {
        this.rideSessionService = rideSessionService;
        this.jwtUtil = jwtUtil;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = getTokenFromQuery(session);
        String rideId = getRideIdFromQuery(session);

        if (token == null || rideId == null || !jwtUtil.validateToken(token)) {
            session.close();
            return;
        }
        String userId = jwtUtil.getIdFromToken(token);
        session.getAttributes().put("userId", userId);
        session.getAttributes().put("rideId", rideId);

        redisTemplate.opsForValue().set("ride:user:socket:" + rideId, session.getId());
        rideSessionService.registerUserSession(rideId, session);

        log.info("✅ User {} connected for ride {}", userId, rideId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String rideId = (String) session.getAttributes().get("rideId");
        String userId = (String) session.getAttributes().get("userId");
        if (rideId == null || userId == null) return;

        JsonNode node = objectMapper.readTree(message.getPayload());

        if (node.has("type") && "CHAT_MESSAGE".equals(node.get("type").asText())) {
            // Accept either "message" or "text"
            String chatMessage = node.has("message") ? node.get("message").asText()
                    : node.has("text") ? node.get("text").asText()
                    : "";
            if (!chatMessage.isEmpty()) {
                rideSessionService.handleChatMessage(rideId, "RIDER", chatMessage);
                log.info("💬 Rider sent chat for ride {}", rideId);
            } else {
                log.warn("⚠️ CHAT_MESSAGE empty for ride {}", rideId);
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String rideId = (String) session.getAttributes().get("rideId");
        if (rideId != null) {
            redisTemplate.delete("ride:user:socket:" + rideId);
            rideSessionService.removeUserSession(rideId);
            log.info("❌ User disconnected for ride {}", rideId);
        }
    }

    private String getTokenFromQuery(WebSocketSession session) {
        String query = session.getUri().getQuery();
        return Arrays.stream(query.split("&"))
                .filter(p -> p.startsWith("token="))
                .map(p -> p.split("=")[1])
                .findFirst().orElse(null);
    }

    private String getRideIdFromQuery(WebSocketSession session) {
        String query = session.getUri().getQuery();
        return Arrays.stream(query.split("&"))
                .filter(p -> p.startsWith("rideId="))
                .map(p -> p.split("=")[1])
                .findFirst().orElse(null);
    }
}
