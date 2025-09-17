package com.pcub.WebSocket.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class WebSocketNotificationRequestDTO {
    @NotBlank
    private String timeToReachSource;

    @NotBlank(message = "Ride ID must not be blank")
    private String rideId;

    @NotBlank(message = "Pickup address must not be blank")
    private String pickupAddress;

    @NotBlank(message = "Drop address must not be blank")
    private String dropAddress;

    @NotNull(message = "Pickup latitude must not be null")
    private Double pickupLat;

    @NotNull(message = "Pickup longitude must not be null")
    private Double pickupLng;
    @NotNull
    private Double dropLat;
    @NotNull
    private Double dropLng;

    @NotBlank(message = "ETA must not be blank")
    private String eta;
    @NotBlank
    private double totalDistance;
    @NotBlank
    private String totalTime;

    @NotBlank(message = "Fare must not be blank")
    private String fare;


    private List<OnlineDriverListDto> drivers;
    private List<DistanceFromSourceDto> distanceFromSources;
  }



