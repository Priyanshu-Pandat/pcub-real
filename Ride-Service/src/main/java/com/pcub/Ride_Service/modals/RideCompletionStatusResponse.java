package com.pcub.Ride_Service.modals;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public  class RideCompletionStatusResponse {
    private boolean isPending;
    private Double distanceFromDrop;
    private LocalDateTime requestedAt;
    private String message;

}
