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
public  class PendingConfirmationDto {
    private Long rideId;
    private String pickupAddress;
    private String dropAddress;
    private String driverName;
    private String driverPhone;
    private Double distanceFromDrop;
    private LocalDateTime requestedAt;
    private Long remainingTimeSeconds;
}

