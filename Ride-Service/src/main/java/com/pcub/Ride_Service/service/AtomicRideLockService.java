package com.pcub.Ride_Service.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
@RequiredArgsConstructor
@Log4j2
public class AtomicRideLockService {

    private final StringRedisTemplate redisTemplate;

    public boolean tryLockRide(Long rideId, Long driverId) {
        String key = "ride:assigned:" + rideId;

        log.info("ride locked in tryLockRide ");
        Boolean success = redisTemplate.opsForValue()
                .setIfAbsent(key, driverId.toString(), Duration.ofSeconds(80)); // 70 sec expiry for safety
        return Boolean.TRUE.equals(success);
    }

    public String getAssignedDriver(Long rideId) {
        String key = "ride:assigned:" + rideId;
        return redisTemplate.opsForValue().get(key);
    }

    public void unlockRide(Long rideId) {
        redisTemplate.delete("ride:assigned:" + rideId);
    }
}
