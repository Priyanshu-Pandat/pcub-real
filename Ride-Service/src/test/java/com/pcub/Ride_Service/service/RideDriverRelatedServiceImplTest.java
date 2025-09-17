package com.pcub.Ride_Service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcub.Ride_Service.RideServiceApplication;
import com.pcub.Ride_Service.dtos.*;
import com.pcub.Ride_Service.entity.Ride;
import com.pcub.Ride_Service.exception.DATANotAvailableException;
import com.pcub.Ride_Service.modals.*;
import com.pcub.Ride_Service.repository.RideRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideDriverRelatedServiceImplTest {

    @Mock
    private RideRepository rideRepository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private HashOperations<String, Object, Object> hashOperations;

    @Mock
    private AtomicRideLockService atomicRideLockService;

    @Mock
    private DistanceService distanceService;

    @Mock
    private RideServiceApplication.NotificationServiceClient notificationServiceClient;

    @Mock
    private ThreadPoolTaskScheduler taskScheduler;

    @Mock
    private RideServiceApplication.DriverServiceClient driverServiceClient;

    @Mock
    private RideServiceApplication.WebsocketServiceClient websocketServiceClient;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private RideDriverRelatedServiceImpl rideService;

    private Ride testRide;
    private Long rideId = 1L;
    private Long driverId = 100L;
    private Long userId = 200L;
    private Double currentLat = 12.9716;
    private Double currentLng = 77.5946;
    private Double dropLat = 12.9716;
    private Double dropLng = 77.5946;

    @BeforeEach
    void setUp() {
        // Setup Redis template mocks
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);

        // Setup test ride
        testRide = new Ride();
        testRide.setRideId(rideId);
        testRide.setUserId(userId);
        testRide.setDriverId(driverId);
        testRide.setStatus(RideStatus.STARTED);
        testRide.setDropLat(dropLat);
        testRide.setDropLng(dropLng);
        testRide.setDropAddress("Test Drop Address");
        testRide.setFare(100.0);
        testRide.setWaitTimeFare(10.0);
    }

    @Test
    void attemptCompleteRide_WithinRadius_ShouldCompleteDirectly() {
        // Arrange
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        // In your test methods:
        DistanceDurationDto mockDistance = new DistanceDurationDto(0.3, 10); // Assuming 0.3 for distance and a dummy duration
// You might need to check the constructor of DistanceDurationDto
// and its setter methods if you want to set specific values like distanceKm
        mockDistance.setDistanceKm(0.3); // If DistanceDurationDto has a setDistanceKm method
     //   mockDistance.setDurationMinutes(10.0); // If DistanceDurationDto has a setDurationMinutes method

        when(distanceService.getDistanceAndDuration(currentLat, currentLng, dropLat, dropLng))
                .thenReturn(mockDistance);
        // Act
        RideCompletionResponse response = rideService.attemptCompleteRide(rideId, driverId, currentLat, currentLng);

        // Assert
        assertTrue(response.isSuccess());
        assertEquals("SUCCESS", response.getStatus());
        assertEquals("Ride completed successfully", response.getMessage());

        // Verify ride completion
        verify(rideRepository).save(any(Ride.class));
        assertEquals(RideStatus.COMPLETED, testRide.getStatus());
        assertNotNull(testRide.getEndTime());

        // Verify Redis cleanup
        verify(redisTemplate).delete("driver:ride:" + driverId);
        verify(redisTemplate).delete("ride:otp:" + rideId);
        verify(redisTemplate).convertAndSend(eq("ride:completed"), anyString());
    }

    @Test
    void attemptCompleteRide_OutsideRadius_ShouldRequestConfirmation() throws Exception {
        // Arrange
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        // In your test methods:
        DistanceDurationDto mockDistance = new DistanceDurationDto(1.1, 10); // Assuming 0.3 for distance and a dummy duration
        mockDistance.setDistanceKm(1.1); // If DistanceDurationDto has a setDistanceKm method
    //    mockDistance.setDurationMinutes(10.0); // If DistanceDurationDto has a setDurationMinutes method

        when(distanceService.getDistanceAndDuration(currentLat, currentLng, dropLat, dropLng))
                .thenReturn(mockDistance);

        when(redisTemplate.hasKey("ride:completion:pending:" + rideId)).thenReturn(false);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");

        // Act
        RideCompletionResponse response = rideService.attemptCompleteRide(rideId, driverId, currentLat, currentLng);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("CONFIRMATION_REQUIRED", response.getStatus());
        assertEquals(1100.0, response.getDistanceFromDrop());

        // Verify Redis storage
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Duration> durationCaptor = ArgumentCaptor.forClass(Duration.class);

        verify(valueOperations).set(keyCaptor.capture(), valueCaptor.capture(), durationCaptor.capture());
        assertEquals("ride:completion:pending:" + rideId, keyCaptor.getValue());
        assertEquals(Duration.ofMinutes(5), durationCaptor.getValue());

        // Verify notification sent
        verify(websocketServiceClient).sendRiderConfirmationRequest(any(RiderConfirmationNotificationDto.class));

        // Verify auto-rejection scheduled
        verify(taskScheduler).schedule(any(Runnable.class), any(Date.class));
    }

    @Test
    void attemptCompleteRide_InvalidRideStatus_ShouldReturnError() {
        // Arrange
        testRide.setStatus(RideStatus.COMPLETED);
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        // Act
        RideCompletionResponse response = rideService.attemptCompleteRide(rideId, driverId, currentLat, currentLng);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("ERROR", response.getStatus());
        assertEquals("Invalid ride status or driver mismatch", response.getMessage());
    }

    @Test
    void attemptCompleteRide_WrongDriver_ShouldReturnError() {
        // Arrange
        testRide.setDriverId(999L); // Different driver
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        // Act
        RideCompletionResponse response = rideService.attemptCompleteRide(rideId, driverId, currentLat, currentLng);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("ERROR", response.getStatus());
        assertEquals("Invalid ride status or driver mismatch", response.getMessage());
    }

    @Test
    void attemptCompleteRide_RideNotFound_ShouldThrowException() {
        // Arrange
        when(rideRepository.findById(rideId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(DATANotAvailableException.class, () ->
                rideService.attemptCompleteRide(rideId, driverId, currentLat, currentLng));
    }

    @Test
    void attemptCompleteRide_ConfirmationAlreadyPending_ShouldReturnPending() {
        // Arrange
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        // In your test methods:
        DistanceDurationDto mockDistance = new DistanceDurationDto(0.3, 10); // Assuming 0.3 for distance and a dummy duration
        mockDistance.setDistanceKm(0.3); // If DistanceDurationDto has a setDistanceKm method

        when(distanceService.getDistanceAndDuration(currentLat, currentLng, dropLat, dropLng))
                .thenReturn(mockDistance);

        when(redisTemplate.hasKey("ride:completion:pending:" + rideId)).thenReturn(true);

        // Act
        RideCompletionResponse response = rideService.attemptCompleteRide(rideId, driverId, currentLat, currentLng);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("PENDING", response.getStatus());
        assertEquals("Waiting for rider confirmation", response.getMessage());
    }

    @Test
    void handleRiderConfirmation_Confirmed_ShouldCompleteRide() throws Exception {
        // Arrange
        String requestJson = "{\"rideId\":1,\"driverId\":100, \"distanceFromDrop\": 500.0, \"requestedAt\": \"2023-10-26T10:00:00\"}"; // Added distanceFromDrop
        CompletionRequest.CompletionRequestBuilder builder = CompletionRequest.builder();
        builder.rideId(rideId);
        builder.driverId(driverId);
        builder.distanceFromDrop(500.0); // Pass a value here
        builder.requestedAt(LocalDateTime.of(2023, 10, 26, 10, 0, 0)); // Also consider setting this if it's a required field
        CompletionRequest mockRequest = builder.build();

        when(valueOperations.get("ride:completion:pending:" + rideId)).thenReturn(requestJson);
        when(objectMapper.readValue(requestJson, CompletionRequest.class)).thenReturn(mockRequest);
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));
        when(hashOperations.get("drivers:fcmToken", driverId)).thenReturn("driver_fcm_token");

        // Act
        RideCompletionResponse response = rideService.handleRiderConfirmation(rideId, userId, true);

        // Assert
        assertTrue(response.isSuccess());
        assertEquals("SUCCESS", response.getStatus());
        assertEquals("Ride completed with rider confirmation", response.getMessage());

        // Verify ride completion
        verify(rideRepository).save(any(Ride.class));
        assertEquals(RideStatus.COMPLETED, testRide.getStatus());

        // Verify cleanup
        verify(redisTemplate).delete("ride:completion:pending:" + rideId);
    }

    @Test
    void handleRiderConfirmation_Rejected_ShouldReturnError() throws Exception {
        // Arrange
        String requestJson = "{\"rideId\":1,\"driverId\":100, \"distanceFromDrop\": 500.0, \"requestedAt\": \"2023-10-26T10:00:00\"}"; // Added distanceFromDrop
        CompletionRequest mockRequest = CompletionRequest.builder()
                .rideId(rideId)
                .driverId(driverId)
                .distanceFromDrop(500.0) // Pass a value here
                .requestedAt(LocalDateTime.of(2023, 10, 26, 10, 0, 0))
                .build();

        when(valueOperations.get("ride:completion:pending:" + rideId)).thenReturn(requestJson);
        when(objectMapper.readValue(requestJson, CompletionRequest.class)).thenReturn(mockRequest);
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));
        when(hashOperations.get("drivers:fcmToken", driverId)).thenReturn("driver_fcm_token");

        // Act
        RideCompletionResponse response = rideService.handleRiderConfirmation(rideId, userId, false);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("ERROR", response.getStatus());
        assertEquals("Ride completion rejected by rider", response.getMessage());

        // Verify ride NOT completed
        verify(rideRepository, never()).save(any(Ride.class));
        assertNotEquals(RideStatus.COMPLETED, testRide.getStatus());

        // Verify cleanup still happens
        verify(redisTemplate).delete("ride:completion:pending:" + rideId);
    }

    @Test
    void handleRiderConfirmation_NoPendingRequest_ShouldReturnError() {
        // Arrange
        when(valueOperations.get("ride:completion:pending:" + rideId)).thenReturn(null);

        // Act
        RideCompletionResponse response = rideService.handleRiderConfirmation(rideId, userId, true);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("ERROR", response.getStatus());
        assertEquals("No pending completion request found", response.getMessage());
    }

    @Test
    void handleRiderConfirmation_WrongUser_ShouldReturnAccessDenied() throws Exception {
        // Arrange
        String requestJson = "{\"rideId\":1,\"driverId\":100, \"distanceFromDrop\": 500.0, \"requestedAt\": \"2023-10-26T10:00:00\"}"; // Added distanceFromDrop
        CompletionRequest mockRequest = CompletionRequest.builder()
                .rideId(rideId)
                .driverId(driverId)
                .distanceFromDrop(500.0) // Pass a value here
                .requestedAt(LocalDateTime.of(2023, 10, 26, 10, 0, 0))
                .build();

        when(valueOperations.get("ride:completion:pending:" + rideId)).thenReturn(requestJson);
        when(objectMapper.readValue(requestJson, CompletionRequest.class)).thenReturn(mockRequest);
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        Long wrongUserId = 999L;

        // Act
        RideCompletionResponse response = rideService.handleRiderConfirmation(rideId, wrongUserId, true);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("ERROR", response.getStatus());
        assertEquals("Access denied", response.getMessage());
    }

    @Test
    void getCompletionStatus_PendingRequest_ShouldReturnStatus() throws Exception {
        // Arrange
        String requestJson = "{\"distanceFromDrop\":800.0,\"requestedAt\":\"2025-01-01T10:00:00\"}";
        CompletionRequest mockRequest = CompletionRequest.builder()
                .distanceFromDrop(800.0)
                .requestedAt(LocalDateTime.of(2025, 1, 1, 10, 0))
                .build();

        when(valueOperations.get("ride:completion:pending:" + rideId)).thenReturn(requestJson);
        when(objectMapper.readValue(requestJson, CompletionRequest.class)).thenReturn(mockRequest);

        // Act
        RideCompletionStatusResponse response = rideService.getCompletionStatus(rideId);

        // Assert
        assertTrue(response.isPending());
        assertEquals(800.0, response.getDistanceFromDrop());
        assertEquals("Waiting for rider confirmation", response.getMessage());
        assertNotNull(response.getRequestedAt());
    }

    @Test
    void getCompletionStatus_NoPendingRequest_ShouldReturnNotPending() {
        // Arrange
        when(valueOperations.get("ride:completion:pending:" + rideId)).thenReturn(null);

        // Act
        RideCompletionStatusResponse response = rideService.getCompletionStatus(rideId);

        // Assert
        assertFalse(response.isPending());
        assertEquals("No pending completion request", response.getMessage());
    }

    @Test
    void completeRide_ShouldUpdateRideAndCleanup() {
        // Arrange
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        // Act
        rideService.completeRide(rideId, driverId);

        // Assert
        assertEquals(RideStatus.COMPLETED, testRide.getStatus());
        assertNotNull(testRide.getEndTime());

        verify(rideRepository).save(testRide);
        verify(redisTemplate).delete("driver:ride:" + driverId);
        verify(redisTemplate).delete("ride:otp:" + rideId);
        verify(redisTemplate).convertAndSend(eq("ride:completed"), anyString());
    }

    @Test
    void startRideWithOtpVerify_ValidOtp_ShouldStartRide() {
        // Arrange
        String validOtp = "1234";
        testRide.setStatus(RideStatus.ASSIGNED);
        testRide.setArrivedAt(LocalDateTime.now().minusMinutes(5));

        when(valueOperations.get("ride:otp:" + rideId)).thenReturn(validOtp);
        when(rideRepository.findById(rideId)).thenReturn(Optional.of(testRide));

        // Act
        boolean result = rideService.startRideWithOtpVerify(rideId, validOtp, driverId);

        // Assert
        assertTrue(result);
        assertEquals(RideStatus.STARTED, testRide.getStatus());
        assertEquals(driverId, testRide.getDriverId());
        assertNotNull(testRide.getStartTime());
        assertTrue(testRide.getWaitTimeFare() > 0); // Should have wait charge

        verify(rideRepository).save(testRide);
        verify(redisTemplate).delete("ride:otp:" + rideId);
    }

    @Test
    void startRideWithOtpVerify_InvalidOtp_ShouldReturnFalse() {
        // Arrange
        String validOtp = "1234";
        String invalidOtp = "5678";

        when(valueOperations.get("ride:otp:" + rideId)).thenReturn(validOtp);

        // Act
        boolean result = rideService.startRideWithOtpVerify(rideId, invalidOtp, driverId);

        // Assert
        assertFalse(result);
        verify(rideRepository, never()).save(any());
        verify(redisTemplate, never()).delete(anyString());
    }
}