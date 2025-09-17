package com.driverService.service;

import com.driverService.exception.DriverNotAvailableException;
import com.driverService.exception.DriverNotFoundException;
import com.driverService.exception.ServiceUnavailableException;
import com.driverService.model.DriverAvailabilityStatus;
import com.driverService.model.DriverLocationUpdateDTO;
import com.driverService.model.DriverStatusUpdateRequestDTO;
import com.driverService.repository.DriverRepo;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.micrometer.core.annotation.Timed;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

@Service
@Slf4j
public class DriverLocationService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private DriverRepo driverRepository;

    private static final String DRIVER_STATUS_HASH = "drivers:status";
    private static final String DRIVER_VEHICLE_HASH = "drivers:vehicle";
    private static final String DRIVER_LAST_UPDATED = "drivers:lastUpdated";
    private static final String DRIVER_FCM_HASH = "drivers:fcmToken";
    private static final String DRIVER_RC_NUMBER_HASH = "drivers:rcNumber";

    private static final long DRIVER_TIMEOUT_SECONDS = 120;

    /**
     * ✅ Driver sets ONLINE / OFFLINE
     */
    @Timed("driver.status.update")
    public DriverLocationUpdateDTO updateDriverStatus(Long driverId, DriverStatusUpdateRequestDTO dto) {
        driverRepository.findById(driverId).orElseThrow(() ->
                new DriverNotFoundException("Driver not found: " + driverId));

        String vehicleType = dto.getVehicleType().name();
        String rcNumber = dto.getRcNumber();
        String geoKey = "drivers:geo:" + vehicleType;

        if (dto.getAvailabilityStatus() == DriverAvailabilityStatus.ONLINE) {
            redisTemplate.execute(new SessionCallback<>() {
                @Override
                public Object execute(RedisOperations operations) throws DataAccessException {
                    operations.multi();
                    operations.opsForHash().put(DRIVER_STATUS_HASH, driverId.toString(), "ONLINE");
                    operations.opsForHash().put(DRIVER_VEHICLE_HASH, driverId.toString(), vehicleType);
                    operations.opsForHash().put(DRIVER_RC_NUMBER_HASH, driverId.toString(), rcNumber);
                    operations.opsForGeo().add(geoKey,
                            new Point(dto.getLongitude(), dto.getLatitude()),
                            driverId.toString());
                    operations.opsForHash().put(DRIVER_FCM_HASH, driverId.toString(), dto.getFcmToken());
                    operations.opsForHash().put(DRIVER_LAST_UPDATED, driverId.toString(),
                            String.valueOf(Instant.now().getEpochSecond()));
                    return operations.exec();
                }
            });
            log.info("[STATUS] Driver {} ONLINE at ({}, {}), type={}, RC={}",
                    driverId, dto.getLatitude(), dto.getLongitude(), vehicleType, rcNumber);
        } else {
            removeDriverFromRedis(driverId);
            log.info("[STATUS] Driver {} OFFLINE & removed", driverId);
        }

        return new DriverLocationUpdateDTO(dto.getLatitude(), dto.getLongitude());
    }

    /**
     * ✅ Auto-remove inactive drivers every 60 sec
     */
    @Scheduled(fixedRate = 60000)
    public void removeInactiveDrivers() {
        Map<Object, Object> lastUpdatedMap = redisTemplate.opsForHash().entries(DRIVER_LAST_UPDATED);
        long now = Instant.now().getEpochSecond();

        for (Map.Entry<Object, Object> entry : lastUpdatedMap.entrySet()) {
            String driverId = (String) entry.getKey();
            long lastUpdated = Long.parseLong((String) entry.getValue());

            if (now - lastUpdated > DRIVER_TIMEOUT_SECONDS) {
                log.warn("[INACTIVE] Driver {} inactive for {}s, removing...", driverId, now - lastUpdated);
                removeDriverFromRedis(Long.parseLong(driverId));
            }
        }
    }

    /**
     * ✅ Remove driver completely from Redis
     */
    public void removeDriverFromRedis(Long driverId) {
        redisTemplate.execute(new SessionCallback<>() {
            @Override
            public Object execute(RedisOperations operations) throws DataAccessException {
                String vehicleType = (String) redisTemplate.opsForHash().get(DRIVER_VEHICLE_HASH, driverId.toString());
                String geoKey = vehicleType != null ? "drivers:geo:" + vehicleType : null;

                operations.multi();
                operations.opsForHash().delete(DRIVER_STATUS_HASH, driverId.toString());
                if (geoKey != null) {
                    operations.opsForGeo().remove(geoKey, driverId.toString());
                }
                operations.opsForHash().delete(DRIVER_VEHICLE_HASH, driverId.toString());
                operations.opsForHash().delete(DRIVER_LAST_UPDATED, driverId.toString());
                operations.opsForHash().delete(DRIVER_FCM_HASH, driverId.toString());
                operations.opsForHash().delete(DRIVER_RC_NUMBER_HASH, driverId.toString());
                return operations.exec();
            }
        });
    }
}
