package com.pcub.Ride_Service.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public  class RiderConfirmationNotificationDto {
    private String rideId;
    private String title;
    private String message;
    private String distanceFromDrop;
    private String dropAddress;
    private String userId;
    private String driverId;
}
