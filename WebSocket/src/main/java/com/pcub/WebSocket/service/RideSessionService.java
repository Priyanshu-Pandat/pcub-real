package com.pcub.WebSocket.service;

import com.pcub.WebSocket.dtos.*;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Log4j2
public class RideSessionService {

    private final Map<String, WebSocketSession> driverSessions = new ConcurrentHashMap<>();
    private final Map<String, WebSocketSession> userSessions = new ConcurrentHashMap<>();
    private final Map<String, String> driverToRideMap = new ConcurrentHashMap<>();

    @Autowired
    private RedisTemplate redisTemplate;

    // ------------------- Session Registration -------------------
    public void registerDriverSession(String driverId, WebSocketSession session) {
        driverSessions.put(driverId, session);
    }

    public void registerUserSession(String rideId, WebSocketSession session) {
        userSessions.put(rideId, session);
    }

    public void removeDriverSession(String driverId) {
        driverSessions.remove(driverId);
        driverToRideMap.remove(driverId); // Clean mapping on disconnect
    }

    public void removeUserSession(String rideId) {
        userSessions.remove(rideId);
    }

    // ------------------- Driver → Ride Mapping -------------------
    public String getRideIdForDriver(String driverId) {
        String rideId = driverToRideMap.get(driverId);
        if (rideId == null) {
            rideId = (String) redisTemplate.opsForValue().get("driver:ride:" + driverId);
            if (rideId != null) {
                linkDriverToRide(driverId, rideId);
            }
        }
        return rideId;
    }

    public void linkDriverToRide(String driverId, String rideId) {
        if (driverId != null && rideId != null) {
            driverToRideMap.put(driverId, rideId);
            log.info("🔗 Linked driver {} to ride {}", driverId, rideId);
        }
    }

    // ------------------- Location Updates -------------------
    public void pushLocationToUser(String rideId, DriverLocationUpdateDTO dto) {
        try {
            WebSocketSession userSession = userSessions.get(rideId);
            if (userSession != null && userSession.isOpen()) {
                String payload = String.format("{\"type\":\"LOCATION\",\"lat\":%f,\"lng\":%f}",
                        dto.getLatitude(), dto.getLongitude());
                userSession.sendMessage(new TextMessage(payload));
            }
        } catch (Exception e) {
            log.error("❌ Failed to push location for rideId {}", rideId, e);
        }
    }

    // ------------------- Out-of-Radius / Ride End Confirmation -------------------
    public void pushRideConformReqToRider(RiderConfirmationNotificationDto request) {
        WebSocketSession userSession = userSessions.get(request.getRideId());
        if (userSession != null && userSession.isOpen()) {
            try {
                String payload = String.format(
                        "{" +
                                "\"type\":\"OUT_LOCATION_RIDE_END_REQUEST\"," +
                                "\"rideId\":\"%s\"," +
                                "\"title\":\"%s\"," +
                                "\"message\":\"%s\"," +
                                "\"distanceFromDrop\":\"%s\"," +
                                "\"dropAddress\":\"%s\"," +
                                "\"options\":[\"I want to drop here\",\"I feel unsafe\",\"Continue to destination\"]" +
                                "}",
                        request.getRideId(),
                        request.getTitle(),
                        request.getMessage(),
                        request.getDistanceFromDrop(),
                        request.getDropAddress()
                );
                userSession.sendMessage(new TextMessage(payload));
                log.info("✅ Sent ride confirmation request for rideId {}", request.getRideId());
            } catch (Exception e) {
                log.error("❌ Failed to send ride confirmation request for rideId {}", request.getRideId(), e);
            }
        } else {
            log.warn("⚠️ Rider session not active for rideId {}", request.getRideId());
        }
    }

    // ------------------- Ride Request to Drivers -------------------
    public void pushRideRequestToDrivers(WebSocketNotificationRequestDTO request) {
        List<OnlineDriverListDto> drivers = request.getDrivers();
        List<DistanceFromSourceDto> dfs = request.getDistanceFromSources();

        if (drivers == null || drivers.isEmpty()) {
            log.warn("⚠️ No drivers found for ride {}", request.getRideId());
            return;
        }

        for (OnlineDriverListDto driver : drivers) {
            String driverId = String.valueOf(driver.getDriverId());
            WebSocketSession session = driverSessions.get(driverId);

            if (session != null && session.isOpen()) {
                try {
                    DistanceFromSourceDto dst = dfs.stream()
                            .filter(d -> d.getDriverId() == driver.getDriverId())
                            .findFirst()
                            .orElse(null);

                    double distanceFromSourceKM = (dst != null) ? dst.getDistanceKm() : 0.0;
                    double extraFare = (dst != null) ? dst.getExtraFare() : 0.0;

                    String payload = String.format(
                            "{" +
                                    "\"type\":\"RIDE_REQUEST\"," +
                                    "\"rideId\":\"%s\"," +
                                    "\"pickup\":\"%s\"," +
                                    "\"drop\":\"%s\"," +
                                    "\"fare\":\"%s\"," +
                                    "\"totalDistance\":\"%s\"," +
                                    "\"totalTime\":\"%s\"," +
                                    "\"extraFare\":%.1f," +
                                    "\"distanceFromSourceKM\":%.1f" +
                                    "}",
                            request.getRideId(),
                            request.getPickupAddress(),
                            request.getDropAddress(),
                            request.getFare(),
                            request.getTotalDistance(),
                            request.getTotalTime(),
                            extraFare,
                            distanceFromSourceKM
                    );

                    session.sendMessage(new TextMessage(payload));
                    log.info("✅ Sent ride request {} to driver {} (distanceFromSource: {} km, extraFare: ₹{})",
                            request.getRideId(), driverId, distanceFromSourceKM, extraFare);

                } catch (Exception e) {
                    log.error("❌ Failed to send ride request to driver {}", driverId, e);
                }
            } else {
                log.warn("⚠️ Driver {} not connected via WebSocket", driverId);
            }
        }
    }

    // ------------------- Chat -------------------
    public void handleChatMessage(String rideId, String sender, String message) {
        try {
            String payload = String.format(
                    "{\"type\":\"CHAT_MESSAGE\",\"rideId\":\"%s\",\"sender\":\"%s\",\"message\":\"%s\"}",
                    rideId, sender, message
            );

            // Rider
            WebSocketSession riderSession = userSessions.get(rideId);
            if (riderSession != null && riderSession.isOpen()) {
                riderSession.sendMessage(new TextMessage(payload));
            }

            // Driver (safely)
            String driverId = driverToRideMap.entrySet().stream()
                    .filter(e -> e.getValue().equals(rideId))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElse(null);

            if (driverId != null) {
                WebSocketSession driverSession = driverSessions.get(driverId);
                if (driverSession != null && driverSession.isOpen()) {
                    driverSession.sendMessage(new TextMessage(payload));
                }
            } else {
                log.warn("⚠️ No driver linked to ride {} yet, chat only sent to rider", rideId);
            }

            log.info("💬 Chat relayed rideId={} sender={} msg={}", rideId, sender, message);
        } catch (Exception e) {
            log.error("❌ Chat relay failed for ride {}", rideId, e);
        }
    }
}
