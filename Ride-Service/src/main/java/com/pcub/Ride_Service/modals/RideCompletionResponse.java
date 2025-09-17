package com.pcub.Ride_Service.modals;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public  class RideCompletionResponse {
    private boolean success;
    private String status; // SUCCESS, PENDING, ERROR
    private String message;
    private Double distanceFromDrop;

    public static RideCompletionResponse success(String message) {
        return RideCompletionResponse.builder()
                .success(true)
                .status("SUCCESS")
                .message(message)
                .build();
    }

    public static RideCompletionResponse confirmationRequired(String message, double distance) {
        return RideCompletionResponse.builder()
                .success(false)
                .status("CONFIRMATION_REQUIRED")
                .message(message)
                .distanceFromDrop(distance)
                .build();
    }

    public static RideCompletionResponse pending(String message) {
        return RideCompletionResponse.builder()
                .success(false)
                .status("PENDING")
                .message(message)
                .build();
    }

    public static RideCompletionResponse error(String message) {
        return RideCompletionResponse.builder()
                .success(false)
                .status("ERROR")
                .message(message)
                .build();
    }
}


