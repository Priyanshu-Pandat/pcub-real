package com.pcub.Ride_Service.dtos;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CancelRideRequest {
    @NotBlank(message = "Cancel reason is required")
    private String reason;
}

