package com.pcub.Ride_Service.dtos;

import com.pcub.Ride_Service.modals.RideStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class RideStatusResponse {
    private RideStatus status;
    private Long driverId; // null if not
    private DriverFrontEndDTO driverDetails; // new: driver ka full details
    private String otp;
}

