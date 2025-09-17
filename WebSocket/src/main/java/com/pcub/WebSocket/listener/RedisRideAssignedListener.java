package com.pcub.WebSocket.listener;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcub.WebSocket.service.RideSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Log4j2
public class RedisRideAssignedListener implements MessageListener {

    private final RideSessionService rideSessionService;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String payload = new String(message.getBody());
        log.info("Received ride:assigned event: {}", payload);
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode json = mapper.readTree(payload);
            String driverId = json.get("driverId").asText();
            String rideId = json.get("rideId").asText();

            // ✅ Update local cache
            rideSessionService.linkDriverToRide(driverId, rideId);
            log.info("Linked driver {} to ride {} in local cache", driverId, rideId);

        } catch (Exception e) {
            log.error("Failed to parse ride:assigned message", e);
        }
    }
}

