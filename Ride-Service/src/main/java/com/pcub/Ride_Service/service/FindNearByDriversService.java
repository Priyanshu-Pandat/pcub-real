package com.pcub.Ride_Service.service;

import com.pcub.Ride_Service.modals.OnlineDriverListDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import io.micrometer.core.annotation.Timed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class FindNearByDriversService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String DRIVER_FCM_HASH = "drivers:fcmToken";

    @Timed(value = "driver.nearby.search")
    public Map<String, List<OnlineDriverListDto>> findNearbyDrivers(
            double latitude, double longitude,
            double radius, String vehicleType, int limit) {

        if (vehicleType == null || vehicleType.isBlank()) {
            throw new IllegalArgumentException("Vehicle type must be provided for nearby search");
        }

        String geoKey = "drivers:geo:" + vehicleType;

        Circle area = new Circle(new Point(longitude, latitude),
                new Distance(radius, Metrics.KILOMETERS));

        RedisGeoCommands.GeoRadiusCommandArgs args = RedisGeoCommands.GeoRadiusCommandArgs
                .newGeoRadiusArgs()
                .includeDistance()
                .includeCoordinates()
                .sortAscending()
                .limit(limit);

        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                redisTemplate.opsForGeo().radius(geoKey, area, args);

        List<OnlineDriverListDto> connectedDrivers = new ArrayList<>();
        List<OnlineDriverListDto> fcmOnlyDrivers = new ArrayList<>();

        for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : results) {
            String driverId = result.getContent().getName();
            double distance = result.getDistance().getValue();

            Point point = result.getContent().getPoint();
            double driverLongitude = point.getX();
            double driverLatitude = point.getY();

            String fcmToken = (String) redisTemplate.opsForHash().get(DRIVER_FCM_HASH, driverId);
            if (fcmToken == null) {
                log.warn("No FCM token found for driverId {}", driverId);
                continue;
            }

            OnlineDriverListDto dto = new OnlineDriverListDto(
                    Long.parseLong(driverId),
                    distance,
                    fcmToken,
                    driverLatitude,
                    driverLongitude
            );

            // Check if driver is connected via WebSocket
            String wsKey = "driver:socket:" + driverId;
            Boolean isConnected = redisTemplate.hasKey(wsKey);

            if (Boolean.TRUE.equals(isConnected)) {
                connectedDrivers.add(dto);
            } else {
                fcmOnlyDrivers.add(dto);
            }
        }

        Map<String, List<OnlineDriverListDto>> resultMap = new HashMap<>();
        resultMap.put("connectedDrivers", connectedDrivers);
        resultMap.put("fcmOnlyDrivers", fcmOnlyDrivers);
        return resultMap;
    }
}
