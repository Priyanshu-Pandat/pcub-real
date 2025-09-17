package com.pcub.notification.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PushNotificationRequestDto {

    @NotBlank(message = "Target token must not be blank")
    private String targetToken;

    @NotBlank
    private String distanceFromSource;

    @NotBlank(message = "Ride ID must not be blank")
    private String rideId;

    @NotBlank(message = "Driver ID must not be blank")
    private String driverId;

    @NotBlank(message = "Pickup address must not be blank")
    private String pickupAddress;

    @NotBlank(message = "Drop address must not be blank")
    private String dropAddress;

    @NotNull(message = "Pickup latitude must not be null")
    private Double pickupLat;

    @NotNull(message = "Pickup longitude must not be null")
    private Double pickupLng;
    @NotBlank
    private String eta;
    @NotBlank
    private String totalDistance;

    @NotBlank(message = "Fare must not be blank")
    private String fare;
    @NotNull
    private Double dropLat ;
    @NotNull
    private Double dropLng;
}
