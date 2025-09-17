package com.pcub.WebSocket.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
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
