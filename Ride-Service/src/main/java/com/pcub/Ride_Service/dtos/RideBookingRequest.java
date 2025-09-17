package com.pcub.Ride_Service.dtos;

import com.pcub.Ride_Service.modals.RideStatus;
import com.pcub.Ride_Service.modals.VehicleType;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RideBookingRequest {

    @NotBlank(message = "Pickup address must not be blank")
    private String pickupAddress;

    @NotBlank(message = "Drop address must not be blank")
    private String dropAddress;

    @NotNull(message = "Pickup latitude must not be null")
    private Double pickupLat;

    @NotNull(message = "Pickup longitude must not be null")
    private Double pickupLng;

    @NotNull(message = "drop latitude must not be null")
    private Double dropLat;

    @NotNull(message = "drop longitude must not be null")
    private Double dropLng;


    @NotBlank(message = "ETA must not be blank")
    private String eta;
    @NotNull
    private double totalDistance;

    @NotNull(message = "Fare must not be blank")
    private double fare;
    @NotNull

    private VehicleType vehicleType;
}
