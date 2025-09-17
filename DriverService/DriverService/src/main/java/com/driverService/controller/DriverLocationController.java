package com.driverService.controller;

import com.driverService.model.*;
import com.driverService.service.DriverLocationService;
import com.driverService.service.RideSessionService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/driver")
@Slf4j  // Lombok annotation to enable logging
public class DriverLocationController {

    @Autowired
    private DriverLocationService driverLocationService;
    @Autowired
    private RideSessionService rideSessionService; // uses Redis




    @PostMapping("/status-online")
    public ResponseEntity<ApiResponse> updateStatusOnline(
            @RequestHeader("X-User-Id") Long driverId,
            @Valid @RequestBody DriverStatusUpdateRequestDTO dto) {

        log.info("Status update request online for driver: {}", driverId);
        if(dto.getAvailabilityStatus()== DriverAvailabilityStatus.ONLINE) {
            driverLocationService.updateDriverStatus(driverId, dto);
        }

        return ResponseEntity.ok(
                new ApiResponse(true,null ,"Driver status updated successfully")
        );
    }

    @PostMapping("/status-offline")
    public ResponseEntity<ApiResponse> updateStatusOffline(
            @RequestHeader("X-User-Id") Long driverId)
             {
        log.info("Status update request offline  for driver: {}", driverId);

            driverLocationService.removeDriverFromRedis(driverId);
            log.info("driver OFFLINE AND REMOVED from REDIS ");

        return ResponseEntity.ok(
                new ApiResponse(true,null ,"Driver OFFLINE AND REMOVED ")
        );
    }




}

