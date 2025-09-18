package com.pcub.Ride_Service.service;

import com.pcub.Ride_Service.dtos.CancelRideRequest;
import com.pcub.Ride_Service.dtos.RideFareSummaryResponse;
import com.pcub.Ride_Service.dtos.RideStatusResponse;
import com.pcub.Ride_Service.entity.Ride;
import com.pcub.Ride_Service.modals.RideCompletionResponse;
import com.pcub.Ride_Service.modals.RideCompletionStatusResponse;

public interface RideDriverRelatedService {
    boolean acceptRide(Long rideId, Long driverId);

    void completeRide(Long rideId, Long driverId);

    boolean startRideWithOtpVerify(Long rideId, String otp,Long driverId);

    void lockRideToDriver(Long rideId, Long driverId);

    RideStatusResponse markRideStatus(Long rideId);

    void markDriverArrived(Long rideId,Double currentLat,Double currentLng);

    RideFareSummaryResponse getRideFareSummary(Long rideId,Double currentLat , Double currentLng);

    RideCompletionResponse attemptCompleteRide(Long rideId, Long driverId,
                                               Double currentLat, Double currentLng);
    RideCompletionResponse handleRiderConfirmation(Long rideId, Long userId, boolean confirmed);
    public Ride cancelRide(Long rideId, Long userId, String role, CancelRideRequest request);

    RideCompletionStatusResponse getCompletionStatus(Long rideId);

}