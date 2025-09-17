package com.pcub.Ride_Service.dtos;

import java.time.LocalDateTime;

public  class CompletionRequest {
    private Long rideId;
    private Long driverId;
    private Double driverLat;
    private Double driverLng;
    private Double dropLat;
    private Double dropLng;
    private Double distanceFromDrop;
    private LocalDateTime requestedAt;

    public static CompletionRequestBuilder builder() {
        return new CompletionRequestBuilder();
    }

    // Getters and setters
    public Long getRideId() { return rideId; }
    public void setRideId(Long rideId) { this.rideId = rideId; }

    public Long getDriverId() { return driverId; }
    public void setDriverId(Long driverId) { this.driverId = driverId; }

    public Double getDistanceFromDrop() { return distanceFromDrop; }
    public void setDistanceFromDrop(Double distanceFromDrop) { this.distanceFromDrop = distanceFromDrop; }

    public LocalDateTime getRequestedAt() { return requestedAt; }
    public void setRequestedAt(LocalDateTime requestedAt) { this.requestedAt = requestedAt; }

    public static class CompletionRequestBuilder {
        private CompletionRequest request = new CompletionRequest();

        public CompletionRequestBuilder rideId(Long rideId) {
            request.setRideId(rideId);
            return this;
        }

        public CompletionRequestBuilder driverId(Long driverId) {
            request.setDriverId(driverId);
            return this;
        }

        public CompletionRequestBuilder driverLat(Double driverLat) {
            request.driverLat = driverLat;
            return this;
        }

        public CompletionRequestBuilder driverLng(Double driverLng) {
            request.driverLng = driverLng;
            return this;
        }

        public CompletionRequestBuilder dropLat(Double dropLat) {
            request.dropLat = dropLat;
            return this;
        }

        public CompletionRequestBuilder dropLng(Double dropLng) {
            request.dropLng = dropLng;
            return this;
        }

        public CompletionRequestBuilder distanceFromDrop(Double distance) {
            request.setDistanceFromDrop(distance);
            return this;
        }

        public CompletionRequestBuilder requestedAt(LocalDateTime requestedAt) {
            request.setRequestedAt(requestedAt);
            return this;
        }

        public CompletionRequest build() {
            return request;
        }
    }
}

