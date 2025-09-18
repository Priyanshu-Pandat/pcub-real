package com.pcub.Ride_Service.entity;
import jakarta.persistence.*;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.pcub.Ride_Service.modals.*;


import java.time.LocalDateTime;

@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Ride {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ride_seq")
    @SequenceGenerator(name = "ride_seq", sequenceName = "ride_sequence", allocationSize = 1)
    private Long rideId;

    private Long userId;     // Who booked the ride
    private Long driverId;   // Assigned driver

    @Enumerated(EnumType.STRING)
    private VehicleType vehicleType;  // Selected vehicle type

    private String pickupAddress;
    private String dropAddress;
    private String eta;
    private Double pickupLat;
    private Double pickupLng;
    private Double dropLat;
    private Double dropLng;
    private Double fare;
    private Double extraFare;
    private Double totalDistance;

    @Enumerated(EnumType.STRING)
    private RideStatus status;


    private Boolean isPaymentCompleted;

    private Boolean isCancelled;
    private String cancelledBy;      // "RIDER" or "DRIVER"
    private String cancelReason;     // reason text
    private LocalDateTime cancelledAt;

    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createdAt;
    private LocalDateTime arrivedAt;    // When driver clicked ‘Arrived’
    private Double waitTimeFare;// Extra wait charge (Rs.)



}
