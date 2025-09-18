package com.pcub.Ride_Service.controller;

import com.pcub.Ride_Service.RideServiceApplication;
import com.pcub.Ride_Service.dtos.*;
import com.pcub.Ride_Service.entity.Ride;
import com.pcub.Ride_Service.exception.DATANotAvailableException;
import com.pcub.Ride_Service.modals.ApiResponse;
import com.pcub.Ride_Service.modals.OnlineDriverListDto;
import com.pcub.Ride_Service.modals.RideCompletionResponse;
import com.pcub.Ride_Service.modals.RideStatus;
import com.pcub.Ride_Service.repository.RideRepository;
import com.pcub.Ride_Service.service.*;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

@RestController
@RequestMapping("/ride")
@Log4j2
@RequiredArgsConstructor
public class RideController {
    @Autowired
    private RidePreviewService ridePreviewService;
    @Autowired
    private RideRepository rideRepository;
    @Autowired
    private FindNearByDriversService findNearByDriversService;

    private final SendNotificationToDriversService sendNotificationToDriversService;

    private final RideDriverRelatedService driverRelatedService;
    private final AtomicRideLockService atomicRideLockService;
    private final RedisTemplate redisTemplate;
    private final RideServiceApplication.DriverServiceClient driverServiceClient;


    @GetMapping("/ridepreviewStoD")
    public ResponseEntity<ApiResponse<FinalFareEstimateResponse>> getRidePreview(
            @RequestParam String sourcePlaceId,
            @RequestParam String destinationPlaceId
    ) {
        log.info("controller is working fine with :{}{}",sourcePlaceId,destinationPlaceId);
        FinalFareEstimateResponse response = ridePreviewService.generateRidePreview(sourcePlaceId, destinationPlaceId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }



    // 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ******  Book The Ride ******** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //


@PostMapping("/book-ride")
public ResponseEntity<ApiResponse> bookRide(
        @Valid @RequestBody RideBookingRequest request,
        @RequestHeader("X-User-Id") Long userId) {

    log.info("🚕 Booking request received: {}", request);

    try {
        // Create and save ride
        Ride ride = new Ride();
        ride.setUserId(userId);
        ride.setPickupAddress(request.getPickupAddress());
        ride.setDropAddress(request.getDropAddress());
        ride.setPickupLat(request.getPickupLat());
        ride.setPickupLng(request.getPickupLng());
        ride.setDropLat(request.getDropLat());
        ride.setDropLng(request.getDropLng());
        ride.setVehicleType(request.getVehicleType());
        ride.setFare(request.getFare());
        ride.setEta(request.getEta());
        ride.setStatus(RideStatus.REQUESTED);
        ride.setCreatedAt(LocalDateTime.now());
        ride.setTotalDistance(request.getTotalDistance());

        Ride savedRide = rideRepository.save(ride);
        Long rideId = savedRide.getRideId();

        log.info("✅ Ride {} created successfully", rideId);

        // Start progressive driver search (Uber/Rapido style)
        sendNotificationToDriversService.startProgressiveDriverSearch(savedRide);

        return ResponseEntity.ok(new ApiResponse<>(
                true,
                savedRide,
                "Ride request submitted. Searching for nearby drivers..."
        ));

    } catch (Exception e) {
        log.error("❌ Error booking ride: {}", e.getMessage(), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiResponse<>(false, null, "Failed to book ride. Please try again."));
    }
}


    // 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ****** Accept Ride APi ******** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //

    @PostMapping("/{rideId}/accept")
    public ResponseEntity<ApiResponse> acceptRide(
            @PathVariable Long rideId,
            @RequestHeader("X-User-Id") Long driverId
    ) {
        log.info("Driver {} trying to accept ride {}", driverId, rideId);
        boolean locked = atomicRideLockService.tryLockRide(rideId, driverId);
        log.info("lock hui ya nhi hui controller me {} ", locked);
        if (locked) {
            driverRelatedService.lockRideToDriver(rideId,driverId);
            log.info("Driver {} got lock for ride {}", driverId, rideId);
            return ResponseEntity.ok(new ApiResponse<>(true, locked, " Ride Accepted"));
        } else {
            log.warn("Driver {} failed to lock ride {} (already assigned)", driverId, rideId);
            return ResponseEntity.ok(new ApiResponse<>(true, null, "Other Driver Already Assigned"));
        }
    }



    // 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ******* increase fare API ******** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖  //


@PostMapping("/retry-ride/{rideId}")
public ResponseEntity<ApiResponse> retryRideWithIncreasedFare(
        @PathVariable Long rideId,
        @RequestBody Map<String, Double> requestBody,
        @RequestHeader("X-User-Id") Long userId) {

    try {
        Double extraAmount = requestBody.get("extraAmount");
        if (extraAmount == null || extraAmount <= 0) {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse<>(false, null, "Invalid extra amount"));
        }

        // Verify ride belongs to user
        Optional<Ride> rideOpt = rideRepository.findById(rideId);
        if (rideOpt.isEmpty() || !rideOpt.get().getUserId().equals(userId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ApiResponse<>(false, null, "Ride not found or access denied"));
        }

        Ride updatedRide = sendNotificationToDriversService.retryWithIncreasedFare(rideId, extraAmount);

        return ResponseEntity.ok(new ApiResponse<>(
                true,
                updatedRide,
                "Ride retry initiated with increased fare. Searching for drivers..."
        ));

    } catch (Exception e) {
        log.error("❌ Error retrying ride {}: {}", rideId, e.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiResponse<>(false, null, "Failed to retry ride"));
    }
}



    // 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ****** check for Ride Accept or reject ****** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //

    @GetMapping("/{rideId}/status")
    public ResponseEntity<ApiResponse<RideStatusResponse>> getRideStatus(@PathVariable Long rideId) {
        RideStatusResponse responseData = driverRelatedService.markRideStatus(rideId);
        return ResponseEntity.ok(new ApiResponse<>(true, responseData, "Ride status check"));
    }




    //🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ****** Check OTP For Ride ****** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //

    @PostMapping("/{rideId}/start-ride")
    public ResponseEntity<ApiResponse> verifyOtp(
            @PathVariable Long rideId,
            @RequestParam String enteredOtp,
            @RequestHeader("X-User-Id") Long userId
    ) {
       boolean verifyRide = driverRelatedService.startRideWithOtpVerify(rideId,enteredOtp,userId);
        if (!verifyRide) {
            return ResponseEntity.badRequest().body(new ApiResponse<>(false, null, "Invalid OTP"));
        }
        return ResponseEntity.ok(new ApiResponse<>(true, null, "OTP verified, ride is now STARTED"));
    }




    //🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ****** COMPLETE the RIDE  ****** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //

       @PostMapping("/{rideId}/complete")
       public ResponseEntity<ApiResponse<RideCompletionResponse>> completeRide(
        @PathVariable Long rideId,
        @RequestHeader("X-User-Id") Long driverId,
        @Valid @RequestBody RideCompletionRequest request
           ) {
             try {
                 log.info("🏁 Driver {} attempting to complete ride {} at location ({}, {})",
                 driverId, rideId, request.getCurrentLat(), request.getCurrentLng());
                 RideCompletionResponse response = driverRelatedService.attemptCompleteRide(
                rideId,
                driverId,
                request.getCurrentLat(),
                request.getCurrentLng()
        );
                 if (response.isSuccess()) {
            return ResponseEntity.ok(new ApiResponse<>(true, response, response.getMessage()));
                 } else if ("CONFIRMATION_REQUIRED".equals(response.getStatus())) {
               return ResponseEntity.ok(new ApiResponse<>(false, response, response.getMessage()));
         }   else if ("PENDING".equals(response.getStatus())) {
            return ResponseEntity.ok(new ApiResponse<>(false, response, response.getMessage()));
         }  else {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse<>(false, response, response.getMessage()));
        }

    } catch (Exception e) {
        log.error("❌ Error completing ride {}: {}", rideId, e.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiResponse<>(false, null, "Failed to complete ride"));
    }
}


    /**
     * Rider confirms or rejects ride completion
     */
    @PostMapping("/{rideId}/confirm-completion")
    public ResponseEntity<ApiResponse<RideCompletionResponse>> confirmRideCompletion(
            @PathVariable Long rideId,
            @RequestHeader("X-User-Id") Long userId,
            @Valid @RequestBody RiderConfirmationRequest request
    ) {
        try {
            /**
             * Mock kr rkha ise mne
             */
            log.info("🧑‍🦱 Rider {} {} ride completion for ride {}",
                    userId, request.isConfirmed() ? "confirmed" : "rejected", rideId);

            RideCompletionResponse response = driverRelatedService.handleRiderConfirmation(
                    rideId,
                    userId,
                    request.isConfirmed()
            );

            HttpStatus status = response.isSuccess() ? HttpStatus.OK : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status)
                    .body(new ApiResponse<>(response.isSuccess(), response, response.getMessage()));

        } catch (Exception e) {
            log.error("❌ Error handling rider confirmation for ride {}: {}", rideId, e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ApiResponse<>(false, null, "Failed to process confirmation"));
        }
    }







    //🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ****** Arrived At Rider Location  ****** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //

    @PostMapping("/{rideId}/arrived")
    public ResponseEntity<ApiResponse> markArrived(@PathVariable Long rideId,
                                              @RequestHeader("X-User-Id") Long driverId,
                                                   @Valid @RequestBody RideCompletionRequest req) {
        driverRelatedService.markDriverArrived(rideId,req.getCurrentLat(),req.getCurrentLng());
        return ResponseEntity.ok(new ApiResponse<>(true, null, "Ride marked as Arrived"));
    }





    //🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ******  Final Fare of Ride   ****** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //


    @GetMapping("/{rideId}/fare-summary")
    public ResponseEntity<ApiResponse> getFareSummary(@PathVariable Long rideId,
                                                      @Valid @RequestBody RideCompletionRequest req ) {
        /*
        driver ki current location bhi ayegi ....
         */
        RideFareSummaryResponse response =  driverRelatedService.getRideFareSummary(rideId,req.getCurrentLat(),req.getCurrentLng());
        return ResponseEntity.ok(new ApiResponse<>(true, response, "Ride final fare"));

    }



    //🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 ******  Cancel Ride   ****** 🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖🔖 //

    @PostMapping("/{rideId}/cancel")
    public ResponseEntity<ApiResponse<Ride>> cancelRide(
            @PathVariable Long rideId,
            @RequestHeader("X-User-Id") Long userId,
            @RequestParam("role") String role,   // "RIDER" or "DRIVER"
            @Valid @RequestBody CancelRideRequest request
    ) {
        try {
            Ride ride = driverRelatedService.cancelRide(rideId, userId, role, request);
            return ResponseEntity.ok(new ApiResponse<>(true, ride, "Ride cancelled successfully"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse<>(false, null, e.getMessage()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ApiResponse<>(false, null, e.getMessage()));
        } catch (DATANotAvailableException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ApiResponse<>(false, null, e.getMessage()));
        } catch (Exception e) {
            log.error("❌ Error cancelling ride {}: {}", rideId, e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ApiResponse<>(false, null, "Failed to cancel ride"));
        }
    }



}




