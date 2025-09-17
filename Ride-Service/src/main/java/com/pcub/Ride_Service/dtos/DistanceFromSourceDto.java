package com.pcub.Ride_Service.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DistanceFromSourceDto {
    private long driverId;
    private double distanceKm;
    private double extraFare;
}

