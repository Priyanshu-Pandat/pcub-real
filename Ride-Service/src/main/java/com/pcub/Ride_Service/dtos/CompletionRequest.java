package com.pcub.Ride_Service.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public  class CompletionRequest {
    private Long rideId;
    private Long driverId;
    private Double driverLat;
    private Double driverLng;
    private Double dropLat;
    private Double dropLng;
    private double distanceFromDrop;
    private LocalDateTime requestedAt;
}
