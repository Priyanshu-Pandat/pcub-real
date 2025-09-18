package com.pcub.Ride_Service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcub.Ride_Service.dtos.*;
import com.pcub.Ride_Service.RideServiceApplication;

import com.pcub.Ride_Service.entity.Ride;
import com.pcub.Ride_Service.exception.DATANotAvailableException;
import com.pcub.Ride_Service.modals.RideCompletionResponse;
import com.pcub.Ride_Service.modals.RideCompletionStatusResponse;
import com.pcub.Ride_Service.modals.RideStatus;
import com.pcub.Ride_Service.repository.RideRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.Metrics;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

@Service
@Log4j2
@RequiredArgsConstructor
public class RideDriverRelatedServiceImpl implements RideDriverRelatedService {

    private static final int FREE_WAIT_MINUTES = 3;
    private static final double WAIT_RATE_PER_MIN = 1.5;
    private static final String DRIVER_STATUS_HASH = "drivers:status";
    private static final String DRIVER_VEHICLE_HASH = "drivers:vehicle";
    private static final double ALLOWED_COMPLETION_RADIUS_METERS = 990.0; // 500 meters
    private static final int RIDER_CONFIRMATION_TIMEOUT_MINUTES = 3; // 5 minutes timeout
    private static final String DRIVER_FCM_HASH = "drivers:fcmToken";
    private static final String USER_FCM_HASH = "user:fcmToken";

    private final RideRepository rideRepository;
    private final StringRedisTemplate redisTemplate;
    private final AtomicRideLockService atomicRideLockService;
    private final DistanceService distanceService;
    private final RideServiceApplication.NotificationServiceClient notificationServiceClient;
    private final ThreadPoolTaskScheduler taskScheduler;
    private final RideServiceApplication.DriverServiceClient driverServiceClient;
    private final RideServiceApplication.WebsocketServiceClient websocketServiceClient;
    private final ObjectMapper objectMapper;

    public boolean acceptRide(Long rideId, Long driverId) {
        int updated = rideRepository.assignRide(rideId, driverId);
        if (updated == 1) {
            log.info("Trying to accept");
            redisTemplate.convertAndSend("ride:accepted", rideId.toString());
            String status = (String) redisTemplate.opsForHash().get(DRIVER_STATUS_HASH, driverId);
            if (!"ONLINE".equals(status)) {
                throw new IllegalStateException("Driver is not online");
            }

            String vehicleType = (String) redisTemplate.opsForHash().get(DRIVER_VEHICLE_HASH, driverId);
            if (vehicleType == null) {
                throw new IllegalStateException("Vehicle type missing for driver " + driverId);
            }
            log.info("get assigned successfully {} " ,(String) redisTemplate.opsForHash().get(DRIVER_VEHICLE_HASH, driverId) );
            redisTemplate.opsForHash().put("ride:status:" + rideId, "status", RideStatus.ASSIGNED.name());
            log.info("status changed successfully {} " ,(String) redisTemplate.opsForHash().get(DRIVER_STATUS_HASH, driverId) );
            redisTemplate.opsForHash().put("ride:status:" + rideId, "driverId", String.valueOf(driverId));
            return true;
        } else {
            return false;
        }
    }


    @Override
    public void completeRide(Long rideId, Long driverId) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new DATANotAvailableException("Ride not found"));

        ride.setStatus(RideStatus.COMPLETED);
        ride.setEndTime(LocalDateTime.now());
        rideRepository.save(ride);

        // ✅ Redis: driver mapping delete
        redisTemplate.delete("driver:ride:" + driverId);

        // ✅ Redis: OTP bhi hata do (safety ke liye)
        redisTemplate.delete("ride:otp:" + rideId);

        // ✅ Pub/Sub: ride completed event push
        String eventJson = "{\"driverId\":" + driverId + ", \"rideId\":" + rideId + "}";
        redisTemplate.convertAndSend("ride:completed", eventJson);

    }

    @Override
    public boolean startRideWithOtpVerify(Long rideId, String otp,Long driverId) {
        String otpKey = "ride:otp:" + rideId;
        // uncomment krna h ise
        /*
        String storedOtp = (String) redisTemplate.opsForValue().get(otpKey);
         */
        String storedOtp = "1234";
        if (storedOtp == null || !storedOtp.equals(otp)) {
            return false;
        }
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new DATANotAvailableException("Ride not found"));

        ride.setStatus(RideStatus.STARTED);
        ride.setDriverId(driverId);
        ride.setStartTime(LocalDateTime.now());

        if (ride.getArrivedAt() != null) {
            long waitedMinutes = Duration.between(ride.getArrivedAt(), ride.getStartTime()).toMinutes();
            long chargeableWait = Math.max(0, waitedMinutes - FREE_WAIT_MINUTES);
            double waitCharge = chargeableWait * WAIT_RATE_PER_MIN;
            ride.setWaitTimeFare(waitCharge);
        } else {
            ride.setWaitTimeFare(0.0);
        }

        rideRepository.save(ride);

        // ✅ OTP Redis se hatao
        redisTemplate.delete(otpKey);
        return true ;

    }

//    @Override
//    public void lockRideToDriver(Long rideId, Long driverId) {
//        // ✅ Redis mapping store
//        redisTemplate.opsForValue().set("driver:ride:" + driverId, String.valueOf(rideId));
//
//        // ✅ Pub/Sub event publish
//        String eventJson = "{\"driverId\":" + driverId + ", \"rideId\":" + rideId + "}";
//        redisTemplate.convertAndSend("ride:assigned", eventJson);
//        log.info("lockRideToDriver method called and status changed to  { }"  );
//
//        // ✅ Notify others if needed
//        redisTemplate.convertAndSend("ride:accepted", rideId + ":" + String.valueOf(driverId));
//        redisTemplate.opsForHash().put("ride:status:" + rideId, "status", RideStatus.ASSIGNED.name());
//
//        // ✅ 🔑 Generate 4 digit OTP & Store in Redis for this ride
//        int otp = new Random().nextInt(9000) + 1000; // 1000 se 9999 tak
//        redisTemplate.opsForValue().set("ride:otp:" + rideId, String.valueOf(otp));
//
//        log.info("Generated OTP for ride {} is {}", rideId, otp);
//    }
       @Override
       public void lockRideToDriver(Long rideId, Long driverId) {
    // 🔑 Redis lock confirm
        redisTemplate.opsForValue().set("ride:assigned:" + rideId, String.valueOf(driverId), Duration.ofMinutes(2));

    // Mapping (optional if needed)
      redisTemplate.opsForValue().set("driver:ride:" + driverId, String.valueOf(rideId));

    // Pub/Sub notify
      String eventJson = "{\"driverId\":" + driverId + ", \"rideId\":" + rideId + "}";
      redisTemplate.convertAndSend("ride:assigned", eventJson);

    // Ride status hash
     redisTemplate.opsForHash().put("ride:status:" + rideId, "status", RideStatus.ASSIGNED.name());
     redisTemplate.opsForHash().put("ride:status:" + rideId, "driverId", String.valueOf(driverId));

    // OTP
    int otp = new Random().nextInt(9000) + 1000;


    /*

    //    redisTemplate.opsForValue().set("ride:otp:" + rideId, String.valueOf(otp));

     */
    //baada me uncomment krna h ise



    log.info("✅ Ride {} assigned to driver {}, OTP {}", rideId, driverId, otp);
}


//    @Override
//    public RideStatusResponse markRideStatus(Long rideId) {
//        String assignedDriver = atomicRideLockService.getAssignedDriver(rideId);
//        log.info("assign hui ya nhi hui : {}  " , assignedDriver );
//        RideStatusResponse responseData ;
//
//        if (assignedDriver != null) {
//            Long driverId = Long.parseLong(assignedDriver);
//            DriverFrontEndDTO driverDetails = driverServiceClient.getDriverById(driverId).getData();
//
//            // ✅ Get OTP from Redis
//            String otp = (String) redisTemplate.opsForValue().get("ride:otp:" + rideId);
//
//            responseData = new RideStatusResponse(RideStatus.ASSIGNED, driverId, driverDetails, otp);
//            log.info("the responseData is : {}", responseData);
//
//        } else {
//            Ride ride = rideRepository.findById(rideId)
//                    .orElseThrow(() -> new DATANotAvailableException("Ride not found"));
//
//            if (ride.getStatus() == RideStatus.ASSIGNED && ride.getDriverId() != null) {
//                Long driverId = ride.getDriverId();
//                DriverFrontEndDTO driverDetails = driverServiceClient.getDriverById(driverId).getData();
//
//                String otp = (String) redisTemplate.opsForValue().get("ride:otp:" + rideId);
//
//                responseData = new RideStatusResponse(RideStatus.ASSIGNED, driverId, driverDetails, otp);
//                log.info("the responseData is in else if  : {}", responseData);
//            }
//            else {
//                responseData = new RideStatusResponse(ride.getStatus(), null, null, null);
//                log.info("the responseData is in else  : {}", responseData);
//            }
//        }
//        return responseData;
//    }
@Override
public RideStatusResponse markRideStatus(Long rideId) {
    // ✅ Redis status first
    Map<Object, Object> statusMap = redisTemplate.opsForHash().entries("ride:status:" + rideId);

    if (!statusMap.isEmpty()) {
        String status = (String) statusMap.get("status");
        String driverIdStr = (String) statusMap.get("driverId");
        String otp = (String) redisTemplate.opsForValue().get("ride:otp:" + rideId);

        if ("ASSIGNED".equals(status) && driverIdStr != null) {
            Long driverId = Long.parseLong(driverIdStr);
            DriverFrontEndDTO driverDetails = driverServiceClient.getDriverById(driverId).getData();
            return new RideStatusResponse(RideStatus.ASSIGNED, driverId, driverDetails, otp);
        }
    }

    // ❌ fallback to DB if Redis empty
    Ride ride = rideRepository.findById(rideId)
            .orElseThrow(() -> new DATANotAvailableException("Ride not found"));
    log.info("DB HIT hua hai ");

    if (ride.getStatus() == RideStatus.ASSIGNED && ride.getDriverId() != null) {
        Long driverId = ride.getDriverId();
        DriverFrontEndDTO driverDetails = driverServiceClient.getDriverById(driverId).getData();
        String otp = (String) redisTemplate.opsForValue().get("ride:otp:" + rideId);
        return new RideStatusResponse(RideStatus.ASSIGNED, driverId, driverDetails, otp);
    }

    return new RideStatusResponse(ride.getStatus(), null, null, null);
}


    @Override
    public void markDriverArrived(Long rideId, Double currentLat, Double currentLng) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new DATANotAvailableException("Ride not found with ID: " + rideId));

        Double pickupLat = ride.getPickupLat();
        Double pickupLng = ride.getPickupLng();
        log.info("the pickup lat lng are {} {} ", pickupLat,pickupLng);
        if (ride.getStatus() == RideStatus.STARTED) {
            throw new RuntimeException("Ride already started, cannot mark arrived again.");
        }

        String geoKey = "ride:pickup:" + rideId;

        // pickup point Redis me add (ideally ride create time par karna chahiye)
        redisTemplate.opsForGeo().add(
                geoKey,
                new Point(pickupLng, pickupLat),
                "pickup:" + rideId
        );

        // Radius = 50 meters
        Circle area = new Circle(new Point(currentLng, currentLat),
                new Distance(50, Metrics.METERS));

        RedisGeoCommands.GeoRadiusCommandArgs args = RedisGeoCommands.GeoRadiusCommandArgs
                .newGeoRadiusArgs()
                .includeDistance()
                .includeCoordinates()
                .limit(1);

        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                redisTemplate.opsForGeo().radius(geoKey, area, args);

        if (results != null && !results.getContent().isEmpty()) {
            // ✅ Driver is within 50m → mark arrived in DB
            ride.setStatus(RideStatus.DRIVER_ARRIVED);
            ride.setArrivedAt(LocalDateTime.now());
            rideRepository.save(ride);

            // ✅ Redis status hash update
            redisTemplate.opsForHash().put("ride:status:" + rideId, "status", RideStatus.DRIVER_ARRIVED.name());
            redisTemplate.opsForHash().put("ride:status:" + rideId, "arrivedAt", ride.getArrivedAt().toString());

            redisTemplate.delete(geoKey);

            log.info("✅ Ride {} marked as ARRIVED in DB and Redis", rideId);

        } else {
            // ❌ Driver is not within 50m
            throw new RuntimeException("Driver not within 50 meters of pickup, cannot mark arrived.");
        }
    }

    @Override
    public RideFareSummaryResponse getRideFareSummary(Long rideId,Double currentLat , Double currentLng) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new DATANotAvailableException("Ride not found with ID: " + rideId));

        double baseFare = ride.getFare();
        double dropLat = ride.getDropLat();
        double dropLng = ride.getDropLng();

        double waitFare = ride.getWaitTimeFare() != null ? ride.getWaitTimeFare() : 0.0;
        double total = baseFare + waitFare;

        return new RideFareSummaryResponse(baseFare, waitFare, total);
    }


    //////             claude ka code for complete the Ride ...    ////////

    @Override
    public RideCompletionResponse attemptCompleteRide(Long rideId, Long driverId,
                                                      Double currentLat, Double currentLng) {
        try {
            Ride ride = rideRepository.findById(rideId)
                    .orElseThrow(() -> new DATANotAvailableException("Ride not found"));

            // Validate ride status and driver
            log.info("the ride details is {} , " , ride);
            if (!validateRideForCompletion(ride, driverId)) {
                return RideCompletionResponse.error("Invalid ride status or driver mismatch");
            }

            // Calculate distance from drop location

            double distanceFromDrop = distanceService.getDistanceAndDuration(
                    currentLat, currentLng,
                    ride.getDropLat(), ride.getDropLng()
            ).getDistanceKm() * 1000; // Convert to meters
            log.info("the drop lat long are {} {} ", ride.getDropLat(),ride.getDropLng());
            log.info("the drop distance is {} : " , distanceFromDrop);
            log.info("🎯 Driver {} attempting to complete ride {} at distance {}m from drop location",
                    driverId, rideId, String.format("%.0f", distanceFromDrop));

            if (distanceFromDrop <= ALLOWED_COMPLETION_RADIUS_METERS) {
                // ✅ Within allowed radius - Complete immediately
                completeRideDirectly(ride, driverId);
                completeRideAndCleanup(ride, driverId);
                return RideCompletionResponse.success("Ride completed successfully");

            } else {
                // ❓ Outside radius - Request rider confirmation
                return requestRiderConfirmation(ride, driverId, currentLat, currentLng, distanceFromDrop);
            }

        } catch (Exception e) {
            log.error("❌ Error completing ride {}: {}", rideId, e.getMessage(), e);
            return RideCompletionResponse.error("Failed to complete ride: " + e.getMessage());
        }
    }

    private boolean validateRideForCompletion(Ride ride, Long driverId) {
        if (ride.getStatus() != RideStatus.STARTED) {
            log.warn("🚫 Cannot complete ride {} - status is {}", ride.getRideId(), ride.getStatus());
            return false;
        }

        if (!ride.getDriverId().equals(driverId)) {
            log.warn("🚫 Driver {} cannot complete ride {} - not assigned to this driver",
                    driverId, ride.getRideId());
            return false;
        }

        return true;
    }

    private RideCompletionResponse requestRiderConfirmation(Ride ride, Long driverId,
                                                            Double driverLat, Double driverLng,
                                                            double distanceFromDrop) {
        try {
            Long rideId = ride.getRideId();
            String confirmationKey = "ride:completion:pending:" + rideId;

            // Check if confirmation already pending
            if (redisTemplate.hasKey(confirmationKey)) {
                return RideCompletionResponse.pending("Waiting for rider confirmation");
            }

            // Store completion request in Redis
            CompletionRequest request = CompletionRequest.builder()
                    .rideId(rideId)
                    .driverId(driverId)
                    .driverLat(driverLat)
                    .driverLng(driverLng)
                    .dropLat(ride.getDropLat())
                    .dropLng(ride.getDropLng())
                    .distanceFromDrop(distanceFromDrop)
                    .requestedAt(LocalDateTime.now())
                    .build();

            // Store with 5-minute expiry
            redisTemplate.opsForValue().set(confirmationKey,
                    objectMapper.writeValueAsString(request),
                    Duration.ofMinutes(RIDER_CONFIRMATION_TIMEOUT_MINUTES));

            // Send notification to rider
            sendRiderConfirmationNotification(ride, distanceFromDrop);

            // Schedule auto-rejection after timeout
            scheduleAutoRejection(rideId);

            log.info("📱 Rider confirmation requested for ride {} - distance {}m from drop",
                    rideId, String.format("%.0f", distanceFromDrop));

            return RideCompletionResponse.confirmationRequired(
                    "Ride completion requires rider confirmation due to distance from drop location",
                    distanceFromDrop
            );

        } catch (Exception e) {
            log.error("❌ Error requesting rider confirmation for ride {}: {}", ride.getRideId(), e.getMessage());
            return RideCompletionResponse.error("Failed to request rider confirmation");
        }
    }


    private void sendRiderConfirmationNotification(Ride ride, double distance) {
        try {

                RiderConfirmationNotificationDto notification = RiderConfirmationNotificationDto.builder()
                        .userId(String.valueOf(ride.getUserId()))
                        .driverId(String.valueOf(ride.getDriverId()))
                        .rideId(ride.getRideId().toString())
                        .title("Ride Completion Confirmation")
                        .message(String.format("Driver wants to end the ride %.0f meters from your destination. Confirm?", distance))
                        .distanceFromDrop(String.format("%.0f", distance))
                        .dropAddress(ride.getDropAddress())
                        .build();

            websocketServiceClient.sendRiderConfirmationRequest(notification);
                log.info("📱 Confirmation notification sent to rider for ride {}", ride.getRideId());

        } catch (Exception e) {
            log.error("❌ Failed to send confirmation notification for ride {}: {}", ride.getRideId(), e.getMessage());
        }
    }

    @Override
    public RideCompletionResponse handleRiderConfirmation(Long rideId, Long userId, boolean confirmed) {
        try {
            String confirmationKey = "ride:completion:pending:" + rideId;
            String requestJson = redisTemplate.opsForValue().get(confirmationKey);

            if (requestJson == null) {
                return RideCompletionResponse.error("No pending completion request found");
            }

            CompletionRequest request = objectMapper.readValue(requestJson, CompletionRequest.class);
            Ride ride = rideRepository.findById(rideId)
                    .orElseThrow(() -> new DATANotAvailableException("Ride not found"));

            // Validate rider owns this ride
            if (!ride.getUserId().equals(userId)) {
                return RideCompletionResponse.error("Access denied");
            }

            if (confirmed) {
                // ✅ Rider confirmed - complete the ride
                completeRideDirectly(ride, request.getDriverId());
                completeRideAndCleanup(ride, request.getDriverId());

                // Notify driver about confirmation
                notifyDriverAboutConfirmation(request.getDriverId(), rideId, true);

                log.info("✅ Ride {} confirmed and completed by rider", rideId);
                return RideCompletionResponse.success("Ride completed with rider confirmation");

            } else {
                // ❌ Rider rejected - keep ride active
                notifyDriverAboutConfirmation(request.getDriverId(), rideId, false);

                log.info("❌ Ride {} completion rejected by rider", rideId);
                return RideCompletionResponse.error("Ride completion rejected by rider");
            }


        } catch (Exception e) {
            log.error("❌ Error handling rider confirmation for ride {}: {}", rideId, e.getMessage());
            return RideCompletionResponse.error("Failed to process confirmation");
        } finally {
            // Clean up Redis key
            redisTemplate.delete("ride:completion:pending:" + rideId);
        }
    }

    private void completeRideDirectly(Ride ride, Long driverId) {
        ride.setStatus(RideStatus.COMPLETED);
        ride.setEndTime(LocalDateTime.now());
        rideRepository.save(ride);

        // Clean up Redis
        redisTemplate.delete("driver:ride:" + driverId);
        redisTemplate.delete("ride:otp:" + ride.getRideId());
        redisTemplate.delete("ride:completion:pending:" + ride.getRideId());

        // Publish completion event
        String eventJson = String.format("{\"driverId\":%d, \"rideId\":%d}", driverId, ride.getRideId());
        redisTemplate.convertAndSend("ride:completed", eventJson);

        log.info("✅ Ride {} completed by driver {}", ride.getRideId(), driverId);
    }

    private void notifyDriverAboutConfirmation(Long driverId, Long rideId, boolean confirmed) {
        try {
            String driverToken = getDriverFCMToken(driverId);
            if (driverToken != null) {
                String message = confirmed ?
                        "Rider confirmed ride completion" :
                        "Rider rejected ride completion. Please reach the destination.";

                // Send notification to driver
                // Implementation depends on your notification service
                log.info("📱 Driver {} notified about confirmation result: {}", driverId, confirmed);
            }
        } catch (Exception e) {
            log.error("❌ Failed to notify driver {} about confirmation: {}", driverId, e.getMessage());
        }
    }

    private void scheduleAutoRejection(Long rideId) {
        Date timeoutAt = Date.from(Instant.now().plusSeconds(RIDER_CONFIRMATION_TIMEOUT_MINUTES * 60));

        taskScheduler.schedule(() -> {
            try {
                String confirmationKey = "ride:completion:pending:" + rideId;
                if (redisTemplate.hasKey(confirmationKey)) {
                    // Auto-reject if no response
                    redisTemplate.delete(confirmationKey);
                    log.info("⏰ Auto-rejected ride completion for ride {} due to timeout", rideId);
                }
            } catch (Exception e) {
                log.error("❌ Error in auto-rejection for ride {}: {}", rideId, e.getMessage());
            }
        }, timeoutAt);
    }

    @Override
    public RideCompletionStatusResponse getCompletionStatus(Long rideId) {
        String confirmationKey = "ride:completion:pending:" + rideId;
        String requestJson = redisTemplate.opsForValue().get(confirmationKey);

        if (requestJson == null) {
            return RideCompletionStatusResponse.builder()
                    .isPending(false)
                    .message("No pending completion request")
                    .build();
        }

        try {
            CompletionRequest request = objectMapper.readValue(requestJson, CompletionRequest.class);
            return RideCompletionStatusResponse.builder()
                    .isPending(true)
                    .distanceFromDrop(request.getDistanceFromDrop())
                    .requestedAt(request.getRequestedAt())
                    .message("Waiting for rider confirmation")
                    .build();

        } catch (Exception e) {
            log.error("❌ Error getting completion status for ride {}: {}", rideId, e.getMessage());
            return RideCompletionStatusResponse.builder()
                    .isPending(false)
                    .message("Error retrieving status")
                    .build();
        }
    }

    // Helper methods
    private String getRiderFCMToken(Long userId) {
        // Implement this method to get rider's FCM token
        // You might need to call User Service
        return  (String) redisTemplate.opsForHash().get(USER_FCM_HASH, userId);

    }

    private String getDriverFCMToken(Long driverId) {
        // Implement this method to get driver's FCM token
        return  (String) redisTemplate.opsForHash().get(DRIVER_FCM_HASH, driverId);

    }
    private void completeRideAndCleanup(Ride ride, Long driverId) {
        Long rideId = ride.getRideId();

        // ✅ 1️⃣ Update DB
        ride.setStatus(RideStatus.COMPLETED);
        ride.setEndTime(LocalDateTime.now());
        rideRepository.save(ride);

        // ✅ 2️⃣ Cleanup Redis keys related to this ride
        redisTemplate.delete("driver:ride:" + driverId);
        redisTemplate.delete("ride:otp:" + rideId);
        redisTemplate.delete("ride:completion:pending:" + rideId);
        redisTemplate.delete("ride:pickup:" + rideId);
        redisTemplate.delete("ride:status:" + rideId);
        redisTemplate.delete("ride:assigned:" + rideId);

        // ✅ 3️⃣ Publish completion event
        String eventJson = String.format("{\"driverId\":%d, \"rideId\":%d}", driverId, rideId);
        redisTemplate.convertAndSend("ride:completed", eventJson);

        log.info("✅ Ride {} COMPLETED and Redis cleaned for driver {}", rideId, driverId);
    }

    public Ride cancelRide(Long rideId, Long userId, String role, CancelRideRequest request) {

        Optional<Ride> rideOpt = rideRepository.findById(rideId);
        if (rideOpt.isEmpty()) {
            throw new DATANotAvailableException("Ride not found");
        }

        Ride ride = rideOpt.get();

        // Already started/completed?
        if (ride.getStatus() == RideStatus.STARTED || ride.getStatus() == RideStatus.COMPLETED) {
            throw new IllegalStateException("Ride already started/completed, cannot cancel");
        }

        // Validation: Rider cancel
        if ("RIDER".equalsIgnoreCase(role) && !ride.getUserId().equals(userId)) {
            throw new SecurityException("Rider not authorized to cancel this ride");
        }

        // Validation: Driver cancel
        if ("DRIVER".equalsIgnoreCase(role) &&
                (ride.getDriverId() == null || !ride.getDriverId().equals(userId))) {
            throw new SecurityException("Driver not authorized to cancel this ride");
        }

        // Update ride
        ride.setStatus(RideStatus.CANCELLED);
        ride.setCancelledBy(role.toUpperCase());
        ride.setCancelReason(request.getReason());
        ride.setCancelledAt(LocalDateTime.now());

        rideRepository.save(ride);

        log.info("❌ Ride {} cancelled by {} (UserId: {}) with reason: {}",
                rideId, role, userId, request.getReason());
        redisTemplate.delete("driver:ride:" + ride.getDriverId());
        redisTemplate.delete("ride:otp:" + rideId);
        redisTemplate.delete("ride:completion:pending:" + rideId);
        redisTemplate.delete("ride:pickup:" + rideId);
        redisTemplate.delete("ride:status:" + rideId);
        redisTemplate.delete("ride:assigned:" + rideId);
        return ride;
    }



}

