package com.pcub.WebSocket.service;

import com.pcub.WebSocket.dtos.DriverLocationUpdateDTO;
import com.pcub.WebSocket.exceptions.DriverNotAvailableException;
import com.pcub.WebSocket.exceptions.ServiceUnavailableException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.micrometer.core.annotation.Timed;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

@Service
@Slf4j
public class DriverLocationService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String DRIVER_STATUS_HASH = "drivers:status";
    private static final String DRIVER_VEHICLE_HASH = "drivers:vehicle";
    private static final String DRIVER_LAST_UPDATED = "drivers:lastUpdated";

    private final Queue<PendingLocationUpdate> pendingUpdates = new ConcurrentLinkedQueue<>();

    @Timed("driver.location.update")
    @CircuitBreaker(name = "redisLocationCB", fallbackMethod = "fallbackLocationUpdate")
    public DriverLocationUpdateDTO updateDriverLocation(String driverId, DriverLocationUpdateDTO dto) {
        String status = (String) redisTemplate.opsForHash().get(DRIVER_STATUS_HASH, driverId);
        if (!"ONLINE".equals(status)) {
            throw new DriverNotAvailableException("Driver is not online");
        }

        String vehicleType = (String) redisTemplate.opsForHash().get(DRIVER_VEHICLE_HASH, driverId);
        if (vehicleType == null) {
            throw new IllegalStateException("Vehicle type missing for driver " + driverId);
        }

        String geoKey = "drivers:geo:" + vehicleType;
        Point point = new Point(dto.getLongitude(), dto.getLatitude());

        redisTemplate.opsForGeo().add(geoKey, point, driverId);
        redisTemplate.opsForHash().put(DRIVER_LAST_UPDATED, driverId,
                String.valueOf(Instant.now().getEpochSecond()));

        log.debug("[LOCATION] Updated driver {}: {}", driverId, point);
        return new DriverLocationUpdateDTO(dto.getLatitude(), dto.getLongitude());
    }

    @Scheduled(fixedRate = 30000)
    public void processPendingUpdates() {
        while (!pendingUpdates.isEmpty()) {
            PendingLocationUpdate update = pendingUpdates.poll();
            try {
                updateDriverLocation(update.driverId(), update.dto());
                log.info("[RETRY] Success for driver {}", update.driverId());
            } catch (Exception e) {
                log.warn("[RETRY] Failed again for driver {}, re-queuing", update.driverId());
                pendingUpdates.add(update);
                break;
            }
        }
    }

    public DriverLocationUpdateDTO fallbackLocationUpdate(String driverId, DriverLocationUpdateDTO dto, Throwable t) {
        log.warn("[FALLBACK] Redis failure, queuing for retry: {}", driverId);
        pendingUpdates.add(new PendingLocationUpdate(driverId, dto));
        return dto;
    }

    private record PendingLocationUpdate(String driverId, DriverLocationUpdateDTO dto) {}
}
