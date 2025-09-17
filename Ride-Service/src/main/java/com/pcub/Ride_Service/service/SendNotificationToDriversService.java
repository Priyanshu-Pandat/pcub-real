package com.pcub.Ride_Service.service;

import com.pcub.Ride_Service.RideServiceApplication.WebsocketServiceClient;
import com.pcub.Ride_Service.RideServiceApplication.NotificationServiceClient;
import com.pcub.Ride_Service.dtos.DistanceFromSourceDto;
import com.pcub.Ride_Service.dtos.PushNotificationRequestDto;
import com.pcub.Ride_Service.dtos.WebSocketNotificationRequestDTO;
import com.pcub.Ride_Service.entity.Ride;
import com.pcub.Ride_Service.exception.DATANotAvailableException;
import com.pcub.Ride_Service.modals.OnlineDriverListDto;
import com.pcub.Ride_Service.modals.RideStatus;
import com.pcub.Ride_Service.repository.RideRepository;
import jakarta.annotation.PreDestroy;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static com.pcub.Ride_Service.modals.RideStatus.NO_DRIVER_FOUND_PENDING_USER_ACTION;

@Service
@RequiredArgsConstructor
@Slf4j
public class SendNotificationToDriversService {
//
//    private final NotificationServiceClient notificationServiceClient;
//    private final RideRepository rideRepository;
//    private final RedisMessageListenerContainer redisContainer;
//    private final AtomicRideLockService atomicRideLockService;
//    private final DistanceService distanceService;
//    private final FindNearByDriversService findNearByDriversService;
//    private final ThreadPoolTaskScheduler fallbackScheduler;
//    private final WebsocketServiceClient websocketServiceClient;
//
//    private final ExecutorService executor = new ThreadPoolExecutor(
//            10, 50, 60L, TimeUnit.SECONDS,
//            new LinkedBlockingQueue<>(500),
//            new ThreadPoolExecutor.CallerRunsPolicy()
//    );
//
//    private final ConcurrentMap<Long, CleanupTask> rideCleanupTasks = new ConcurrentHashMap<>();
//
//    public void pushRideRequestToNearbyDrivers(Ride ride, List<OnlineDriverListDto> drivers) {
//
//
//        Long rideId = ride.getRideId();
//        log.info("📌 Sending ride request to {} drivers for ride {}", drivers.size(), rideId);
//
//        if (rideCleanupTasks.containsKey(rideId)) {
//            log.warn("Ride {} already has active notification process. Skipping duplicate call.", rideId);
//            return;
//        }
//
//        MessageListener listener = (message, pattern) -> {
//            try {
//                String body = new String(message.getBody());
//                String[] parts = body.split(":", 2);
//                if (parts.length != 2) return;
//
//                Long msgRideId = Long.parseLong(parts[0]);
//                Long driverId = Long.parseLong(parts[1]);
//
//                if (msgRideId.equals(rideId)) {
//                    executor.submit(() -> handleDriverAcceptance(rideId, driverId));
//                }
//            } catch (Exception e) {
//                log.error("Error processing driver acceptance for ride {}", rideId, e);
//            }
//        };
//
//        Runnable fallbackTask = () -> {
//            try {
//                handleNoDriverFound(rideId);
//            } catch (Exception e) {
//                log.error("Fallback task failed for ride {}", rideId, e);
//            }
//        };
//
//        Date timeoutAt = Date.from(Instant.now().plusSeconds(60));
//        ScheduledFuture<?> scheduledFuture = fallbackScheduler.schedule(fallbackTask, timeoutAt);
//
//        redisContainer.addMessageListener(listener, new ChannelTopic("ride:accepted"));
//        rideCleanupTasks.put(rideId, new CleanupTask(listener, fallbackTask, scheduledFuture));
//
//
//        drivers.forEach(driver -> executor.submit(() -> sendNotificationToDriverParallel(ride, driver)));
//
//        try {
//            log.info("📡 WebSocket ke liye chij bn rhi h  {}", rideId);
//
//            List<DistanceFromSourceDto> distanceList = drivers.stream().map(driver -> {
//                double distanceKm = distanceService.getDistanceAndDuration(
//                        driver.getLat(), driver.getLng(),
//                        ride.getPickupLat(), ride.getPickupLng()
//                ).getDistanceKm();
//
//                double baseDistanceKm = 2.0;
//                double extraPerKm = 5.5;
//                double extraFare = 0;
//                if (distanceKm > baseDistanceKm) {
//                    extraFare = Math.round((distanceKm - baseDistanceKm) * extraPerKm * 10.0) / 10.0;
//                }
//
//                return DistanceFromSourceDto.builder()
//                        .driverId(driver.getDriverId())
//                        .distanceKm(distanceKm)
//                        .extraFare(extraFare)
//                        .build();
//            }).toList();
//
//            WebSocketNotificationRequestDTO wsRequest = WebSocketNotificationRequestDTO.builder()
//                    .rideId(ride.getRideId().toString())
//                    .pickupAddress(ride.getPickupAddress())
//                    .dropAddress(ride.getDropAddress())
//                    .eta(ride.getEta())
//                    .fare(ride.getFare().toString())
//                    .extraFare(String.valueOf(ride.getExtraFare()))
//                    .pickupLat(ride.getPickupLat())
//                    .pickupLng(ride.getPickupLng())
//                    .dropLat(ride.getDropLat())
//                    .dropLng(ride.getDropLng())
//                    .rideStatus(ride.getStatus())
//                    .drivers(drivers)
//                    .totalDistance(ride.getTotalDistance())
//                    .distanceFromSources(distanceList) // ✅ ab driver ke hisaab se distance bhi ja rha hai
//                    .build();
//
//            log.info("📡 WebSocket push sending for ride {}", rideId);
//
//            websocketServiceClient.pushViaWebSocket(wsRequest);
//            log.info("📡 WebSocket push sent for ride {}", rideId);
//        } catch (Exception e) {
//            log.error("❌ Failed to send WebSocket notification for ride {}", rideId, e);
//        }
//
//        log.info("✅ Ride {} notifications dispatched. Fallback scheduled.", rideId);
//    }
//
//
//    @Transactional
//    public void handleDriverAcceptance(Long rideId, Long driverId) {
//        try {
//            if (!atomicRideLockService.tryLockRide(rideId, driverId)) {
//                log.info("Race: Ride {} already accepted by another driver", rideId);
//                return;
//            }
//
//            Ride ride = rideRepository.findById(rideId)
//                    .orElseThrow(() -> new DATANotAvailableException("Ride not found"));
//
//            if (ride.getStatus() != RideStatus.REQUESTED) {
//                log.info("Ride {} is no longer pending (status: {})", rideId, ride.getStatus());
//                return;
//            }
//
//            ride.setDriverId(driverId);
//            ride.setStatus(RideStatus.ASSIGNED);
//            rideRepository.save(ride);
//
//            log.info("✅ Ride {} assigned to driver {}", rideId, driverId);
//
//        } catch (Exception e) {
//            log.error("Error assigning ride {} to driver {}", rideId, driverId, e);
//        } finally {
//            cleanup(rideId);
//        }
//    }
//
//    private void sendNotificationToDriverParallel(Ride ride, OnlineDriverListDto driver) {
//        try {
//            double distanceKm = distanceService.getDistanceAndDuration(
//                    driver.getLat(), driver.getLng(),
//                    ride.getPickupLat(), ride.getPickupLng()
//            ).getDistanceKm();
//
//            double baseDistanceKm = 2.0;
//            double extraPerKm = 5.5;
//            double extraFare = 0 ;
//            if (distanceKm > baseDistanceKm) {
//                double extraDistance = distanceKm - baseDistanceKm;
//                 extraFare = Math.round(extraDistance * extraPerKm * 10.0) / 10.0; // Round to 1 decimal
//                ride.setExtraFare(extraFare);
//            }
//
//
//            PushNotificationRequestDto push = PushNotificationRequestDto.builder()
//                    .targetToken(driver.getFcmToken())
//                    .rideId(ride.getRideId().toString())
//                    .driverId(driver.getDriverId().toString())
//                    .distanceFromSource(String.valueOf(distanceKm))
//                    .eta(ride.getEta())
//                    .pickupAddress(ride.getPickupAddress())
//                    .dropAddress(ride.getDropAddress())
//                    .fare(ride.getFare().toString())
//                    .pickupLat(ride.getPickupLat())
//                    .extraFare(String.valueOf(ride.getExtraFare()))
//                    .pickupLng(ride.getPickupLng())
//                    .dropLat(ride.getDropLat())
//                    .dropLng(ride.getDropLng())
//                    .build();
//
//            boolean sent = notificationServiceClient.sendRideRequest(push).hasBody();
//            if (sent) {
//                log.info("✅ Push sent to driver {}", driver.getDriverId());
//            } else {
//                log.warn("❌ Push failed for driver {}", driver.getDriverId());
//            }
//
//        } catch (Exception e) {
//            log.error("Push send error for driver {}: {}", driver.getDriverId(), e.getMessage());
//        }
//    }
//
//    @Transactional
//    public void handleNoDriverFound(Long rideId) {
//        String assignedDriver = atomicRideLockService.getAssignedDriver(rideId);
//        if (assignedDriver != null) {
//            log.info("✅ Ride {} was assigned by driver {} before timeout", rideId, assignedDriver);
//            cleanup(rideId);
//            return;
//        }
//
//        Optional<Ride> rideOpt = rideRepository.findById(rideId);
//        if (rideOpt.isEmpty()) {
//            log.warn("Ride {} not found during fallback", rideId);
//            cleanup(rideId);
//            return;
//        }
//
//        Ride ride = rideOpt.get();
//        if (ride.getStatus() != RideStatus.REQUESTED) {
//            log.info("Ride {} already {} (not requested)", rideId, ride.getStatus());
//            cleanup(rideId);
//            return;
//        }
//
//        ride.setStatus(RideStatus.NO_DRIVER_FOUND_PENDING_USER_ACTION);
//        rideRepository.save(ride);
//        log.info("❌ Fallback: No driver found for ride {}", rideId);
//
//        cleanup(rideId);
//    }
//
//    @Transactional
//    public Ride retryWithIncreasedFare(Long rideId, Double extraAmount) {
//        Ride ride = rideRepository.findById(rideId)
//                .orElseThrow(() -> new DATANotAvailableException("Ride not found"));
//
//        if (ride.getStatus() != RideStatus.NO_DRIVER_FOUND_PENDING_USER_ACTION) {
//            log.warn("Cannot retry: Ride {} is {}", rideId, ride.getStatus());
//            return ride;
//        }
//
//        double newFare = ride.getFare() + extraAmount;
//        ride.setExtraFare(extraAmount);
//        ride.setFare(newFare);
//        ride.setStatus(RideStatus.REQUESTED);
//        rideRepository.save(ride);
//
//        log.info("💰 Fare increased for ride {} to {}", rideId, newFare);
//
//        cleanup(rideId);
//
//        return ride; // Controller will call pushRideRequestToNearbyDrivers()
//    }
//
//    private void cleanup(Long rideId) {
//        CleanupTask task = rideCleanupTasks.remove(rideId);
//        if (task == null) return;
//
//        try {
//            redisContainer.removeMessageListener(task.listener());
//            task.scheduledFuture().cancel(false);
//            atomicRideLockService.unlockRide(rideId);
//            log.info("🔓 Cleanup done for ride {}", rideId);
//        } catch (Exception e) {
//            log.warn("❗ Error during cleanup for ride {}", rideId, e);
//        }
//    }
//
//    @PreDestroy
//    public void shutdown() {
//        log.info("Shutting down SendNotificationToDriversService...");
//
//        rideCleanupTasks.values().forEach(task -> {
//            try {
//                task.scheduledFuture().cancel(true);
//            } catch (Exception e) {
//                log.warn("Couldn't cancel fallback task", e);
//            }
//        });
//
//        if (redisContainer.isRunning()) {
//            redisContainer.stop();
//        }
//
//        executor.shutdown();
//        try {
//            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
//                executor.shutdownNow();
//            }
//        } catch (InterruptedException e) {
//            executor.shutdownNow();
//            Thread.currentThread().interrupt();
//        }
//
//        fallbackScheduler.shutdown();
//
//        log.info("✅ Shutdown complete.");
//    }
//
//    private record CleanupTask(MessageListener listener,
//                               Runnable fallbackTask,
//                               ScheduledFuture<?> scheduledFuture) {
//    }
private final NotificationServiceClient notificationServiceClient;
    private final RideRepository rideRepository;
    private final RedisMessageListenerContainer redisContainer;
    private final AtomicRideLockService atomicRideLockService;
    private final DistanceService distanceService;
    private final FindNearByDriversService findNearByDriversService;
    private final ThreadPoolTaskScheduler progressiveScheduler;
    private final WebsocketServiceClient websocketServiceClient;

    private final ExecutorService executor = new ThreadPoolExecutor(
            10, 50, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(500),
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    // Progressive radius configuration like Uber/Rapido
    private final List<Double> PROGRESSIVE_RADIUS = List.of(0.5, 1.0, 1.5, 2.0, 3.0,3.5,4.0);
    private final int WAIT_TIME_SECONDS = 9; // Wait 7 seconds between each radius expansion
    private final int FINAL_TIMEOUT_SECONDS = 60; // Total timeout

    private final ConcurrentMap<Long, ProgressiveRideTask> activeRideTasks = new ConcurrentHashMap<>();

    public void startProgressiveDriverSearch(Ride ride) {
        Long rideId = ride.getRideId();

        if (activeRideTasks.containsKey(rideId)) {
            log.warn("🚫 Ride {} already has active progressive search. Skipping.", rideId);
            return;
        }

        log.info("🎯 Starting progressive driver search for ride {}", rideId);

        // Setup Redis listener for driver acceptance
        MessageListener listener = createDriverAcceptanceListener(rideId);
        redisContainer.addMessageListener(listener, new ChannelTopic("ride:accepted"));

        // Create progressive search task
        ProgressiveRideTask task = new ProgressiveRideTask(ride, listener, 0);
        activeRideTasks.put(rideId, task);

        // Start the progressive search
        scheduleNextRadiusSearch(task);

        // Schedule final timeout
        ScheduledFuture<?> finalTimeout = progressiveScheduler.schedule(
                () -> handleFinalTimeout(rideId),
                Date.from(Instant.now().plusSeconds(FINAL_TIMEOUT_SECONDS))
        );
        task.setFinalTimeoutTask(finalTimeout);
    }

    private void scheduleNextRadiusSearch(ProgressiveRideTask task) {
        Long rideId = task.getRide().getRideId();
        int currentRadiusIndex = task.getCurrentRadiusIndex();

        // Check if ride is still active
        if (!activeRideTasks.containsKey(rideId)) {
            log.info("🛑 Ride {} no longer active, stopping progressive search", rideId);
            return;
        }

        // Check if we've exhausted all radius options
        if (currentRadiusIndex >= PROGRESSIVE_RADIUS.size()) {
            log.warn("📍 All radius exhausted for ride {}, waiting for final timeout", rideId);
            return;
        }

        Double currentRadius = PROGRESSIVE_RADIUS.get(currentRadiusIndex);
        Ride ride = task.getRide();

        log.info("🔍 Searching drivers within {}km for ride {} (attempt {})",
                currentRadius, rideId, currentRadiusIndex + 1);

        // Find drivers in current radius
        executor.submit(() -> searchAndNotifyDriversInRadius(ride, currentRadius, task));
    }

    private void searchAndNotifyDriversInRadius(Ride ride, Double radius, ProgressiveRideTask task) {
        try {
            Long rideId = ride.getRideId();

            // Check if ride is still active
            if (!activeRideTasks.containsKey(rideId)) {
                return;
            }

            Map<String, List<OnlineDriverListDto>> resultMap = findNearByDriversService.findNearbyDrivers(
                    ride.getPickupLat(),
                    ride.getPickupLng(),
                    radius,
                    String.valueOf(ride.getVehicleType()),
                    15 // Limit drivers per radius
            );

            List<OnlineDriverListDto> wsDrivers = resultMap.get("connectedDrivers");
            List<OnlineDriverListDto> fcmDrivers = resultMap.get("fcmOnlyDrivers");

            int totalDrivers = (wsDrivers != null ? wsDrivers.size() : 0) +
                    (fcmDrivers != null ? fcmDrivers.size() : 0);

            if (totalDrivers == 0) {
                log.info("❌ No drivers found in {}km radius for ride {}", radius, rideId);
                moveToNextRadius(task);
                return;
            }

            log.info("✅ Found {} drivers in {}km radius for ride {}", totalDrivers, radius, rideId);

            // Send notifications to drivers
            if (wsDrivers != null && !wsDrivers.isEmpty()) {
                wsDrivers.forEach(driver ->
                        executor.submit(() -> sendNotificationToDriver(ride, driver, radius))
                );
            }

            if (fcmDrivers != null && !fcmDrivers.isEmpty()) {
                fcmDrivers.forEach(driver ->
                        executor.submit(() -> sendNotificationToDriver(ride, driver, radius))
                );
            }

            // Send WebSocket notification
            sendWebSocketNotification(ride, wsDrivers, fcmDrivers, radius);

            // Schedule next radius search after wait time
            ScheduledFuture<?> nextRadiusTask = progressiveScheduler.schedule(
                    () -> moveToNextRadius(task),
                    Date.from(Instant.now().plusSeconds(WAIT_TIME_SECONDS))
            );

            task.setCurrentRadiusTask(nextRadiusTask);

        } catch (Exception e) {
            log.error("❌ Error in radius search for ride {}: {}", ride.getRideId(), e.getMessage(), e);
            moveToNextRadius(task);
        }
    }

    private void moveToNextRadius(ProgressiveRideTask task) {
        Long rideId = task.getRide().getRideId();

        // Check if ride was accepted
        String assignedDriver = atomicRideLockService.getAssignedDriver(rideId);
        if (assignedDriver != null) {
            log.info("✅ Ride {} accepted by driver {} during progressive search", rideId, assignedDriver);
            cleanup(rideId);
            return;
        }

        // Move to next radius
        task.setCurrentRadiusIndex(task.getCurrentRadiusIndex() + 1);
        scheduleNextRadiusSearch(task);
    }

    private void sendNotificationToDriver(Ride ride, OnlineDriverListDto driver, Double searchRadius) {
        try {
            double distanceKm = distanceService.getDistanceAndDuration(
                    driver.getLat(), driver.getLng(),
                    ride.getPickupLat(), ride.getPickupLng()
            ).getDistanceKm();

            // Calculate extra fare based on distance
            double baseDistanceKm = 2.0;
            double extraPerKm = 5.5;
            double extraFare = 0;
            if (distanceKm > baseDistanceKm) {
                extraFare = Math.round((distanceKm - baseDistanceKm) * extraPerKm * 10.0) / 10.0;
            }

            PushNotificationRequestDto push = PushNotificationRequestDto.builder()
                    .targetToken(driver.getFcmToken())
                    .rideId(ride.getRideId().toString())
                    .driverId(driver.getDriverId().toString())
                    .distanceFromSource(String.valueOf(distanceKm))
                    .eta(ride.getEta())
                    .pickupAddress(ride.getPickupAddress())
                    .dropAddress(ride.getDropAddress())
                    .fare(ride.getFare().toString())
                    .extraFare(String.valueOf(extraFare))
                    .pickupLat(ride.getPickupLat())
                    .pickupLng(ride.getPickupLng())
                    .dropLat(ride.getDropLat())
                    .dropLng(ride.getDropLng())
                    .build();

            boolean sent = notificationServiceClient.sendRideRequest(push).hasBody();
            if (sent) {
                log.info("📱 Push sent to driver {} ({}km away, search radius: {}km)",
                        driver.getDriverId(), String.format("%.2f", distanceKm), searchRadius);
            } else {
                log.warn("❌ Push failed for driver {} in {}km radius", driver.getDriverId(), searchRadius);
            }

        } catch (Exception e) {
            log.error("❌ Error sending notification to driver {}: {}", driver.getDriverId(), e.getMessage());
        }
    }

    private void sendWebSocketNotification(Ride ride, List<OnlineDriverListDto> wsDrivers,
                                           List<OnlineDriverListDto> fcmDrivers, Double radius) {
        try {
            List<OnlineDriverListDto> allDrivers = new ArrayList<>();
            if (wsDrivers != null) allDrivers.addAll(wsDrivers);
            if (fcmDrivers != null) allDrivers.addAll(fcmDrivers);

            List<DistanceFromSourceDto> distanceList = allDrivers.stream().map(driver -> {
                double distanceKm = distanceService.getDistanceAndDuration(
                        driver.getLat(), driver.getLng(),
                        ride.getPickupLat(), ride.getPickupLng()
                ).getDistanceKm();

                double baseDistanceKm = 2.0;
                double extraPerKm = 5.5;
                double extraFare = 0;
                if (distanceKm > baseDistanceKm) {
                    extraFare = Math.round((distanceKm - baseDistanceKm) * extraPerKm * 10.0) / 10.0;
                }

                return DistanceFromSourceDto.builder()
                        .driverId(driver.getDriverId())
                        .distanceKm(distanceKm)
                        .extraFare(extraFare)
                        .build();
            }).toList();

            WebSocketNotificationRequestDTO wsRequest = WebSocketNotificationRequestDTO.builder()
                    .rideId(ride.getRideId().toString())
                    .pickupAddress(ride.getPickupAddress())
                    .dropAddress(ride.getDropAddress())
                    .eta(ride.getEta())
                    .fare(ride.getFare().toString())
                    .extraFare(String.valueOf(ride.getExtraFare()))
                    .pickupLat(ride.getPickupLat())
                    .pickupLng(ride.getPickupLng())
                    .dropLat(ride.getDropLat())
                    .dropLng(ride.getDropLng())
                    .rideStatus(ride.getStatus())
                    .drivers(allDrivers)
                    .totalDistance(ride.getTotalDistance())
                    .distanceFromSources(distanceList)
                    .build();

            websocketServiceClient.pushViaWebSocket(wsRequest);
            log.info("🌐 WebSocket notification sent for ride {} at {}km radius", ride.getRideId(), radius);

        } catch (Exception e) {
            log.error("❌ WebSocket notification failed for ride {}: {}", ride.getRideId(), e.getMessage());
        }
    }

    private MessageListener createDriverAcceptanceListener(Long rideId) {
        return (message, pattern) -> {
            try {
                String body = new String(message.getBody());
                String[] parts = body.split(":", 2);
                if (parts.length != 2) return;

                Long msgRideId = Long.parseLong(parts[0]);
                Long driverId = Long.parseLong(parts[1]);

                if (msgRideId.equals(rideId)) {
                    executor.submit(() -> handleDriverAcceptance(rideId, driverId));
                }
            } catch (Exception e) {
                log.error("❌ Error processing driver acceptance for ride {}: {}", rideId, e.getMessage());
            }
        };
    }

    @Transactional
    public void handleDriverAcceptance(Long rideId, Long driverId) {
        try {
            if (!atomicRideLockService.tryLockRide(rideId, driverId)) {
                log.info("🏃‍♂️ Race condition: Ride {} already accepted by another driver", rideId);
                return;
            }

            Ride ride = rideRepository.findById(rideId)
                    .orElseThrow(() -> new DATANotAvailableException("Ride not found"));

            if (ride.getStatus() != RideStatus.REQUESTED) {
                log.info("🚫 Ride {} is no longer pending (status: {})", rideId, ride.getStatus());
                return;
            }

            ride.setDriverId(driverId);
            ride.setStatus(RideStatus.ASSIGNED);
            rideRepository.save(ride);

            log.info("✅ Ride {} successfully assigned to driver {}", rideId, driverId);

        } catch (Exception e) {
            log.error("❌ Error assigning ride {} to driver {}: {}", rideId, driverId, e.getMessage());
        } finally {
            cleanup(rideId);
        }
    }

    private void handleFinalTimeout(Long rideId) {
        try {
            String assignedDriver = atomicRideLockService.getAssignedDriver(rideId);
            if (assignedDriver != null) {
                log.info("✅ Ride {} was assigned by driver {} before final timeout", rideId, assignedDriver);
                cleanup(rideId);
                return;
            }

            Optional<Ride> rideOpt = rideRepository.findById(rideId);
            if (rideOpt.isEmpty()) {
                log.warn("❓ Ride {} not found during final timeout", rideId);
                cleanup(rideId);
                return;
            }

            Ride ride = rideOpt.get();
            if (ride.getStatus() != RideStatus.REQUESTED) {
                log.info("ℹ️ Ride {} already processed (status: {})", rideId, ride.getStatus());
                cleanup(rideId);
                return;
            }

            ride.setStatus(NO_DRIVER_FOUND_PENDING_USER_ACTION);
            log.info("ride status changed to {} " ," NO_DRIVER_FOUND_PENDING_USER_ACTION ");
            rideRepository.save(ride);

            log.info("⏰ Final timeout: No driver found for ride {} after progressive search", rideId);

        } catch (Exception e) {
            log.error("❌ Error in final timeout handling for ride {}: {}", rideId, e.getMessage());
        } finally {
            cleanup(rideId);
        }
    }

    @Transactional
    public Ride retryWithIncreasedFare(Long rideId, Double extraAmount) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new DATANotAvailableException("Ride not found"));

        if (ride.getStatus() != NO_DRIVER_FOUND_PENDING_USER_ACTION) {
            log.warn("🚫 Cannot retry: Ride {} is {}", rideId, ride.getStatus());
            return ride;
        }

        double newFare = ride.getFare() + extraAmount;
        ride.setExtraFare(extraAmount);
        ride.setFare(newFare);
        ride.setStatus(RideStatus.REQUESTED);
        rideRepository.save(ride);

        log.info("💰 Fare increased for ride {} to {} (extra: {})", rideId, newFare, extraAmount);

        // Restart progressive search with new fare
        startProgressiveDriverSearch(ride);

        return ride;
    }

    private void cleanup(Long rideId) {
        ProgressiveRideTask task = activeRideTasks.remove(rideId);
        if (task == null) return;

        try {
            // Remove Redis listener
            redisContainer.removeMessageListener(task.getListener());

            // Cancel scheduled tasks
            if (task.getCurrentRadiusTask() != null) {
                task.getCurrentRadiusTask().cancel(false);
            }
            if (task.getFinalTimeoutTask() != null) {
                task.getFinalTimeoutTask().cancel(false);
            }

            // Unlock ride
            atomicRideLockService.unlockRide(rideId);

            log.info("🧹 Cleanup completed for ride {}", rideId);

        } catch (Exception e) {
            log.warn("⚠️ Error during cleanup for ride {}: {}", rideId, e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        log.info("🔄 Shutting down SendNotificationToDriversService...");

        activeRideTasks.values().forEach(task -> {
            try {
                if (task.getCurrentRadiusTask() != null) {
                    task.getCurrentRadiusTask().cancel(true);
                }
                if (task.getFinalTimeoutTask() != null) {
                    task.getFinalTimeoutTask().cancel(true);
                }
            } catch (Exception e) {
                log.warn("⚠️ Error cancelling tasks during shutdown", e);
            }
        });

        if (redisContainer.isRunning()) {
            redisContainer.stop();
        }

        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }

        progressiveScheduler.shutdown();
        log.info("✅ Shutdown complete.");
    }

    // Inner class to track progressive ride search
    @Data
    @AllArgsConstructor
    private static class ProgressiveRideTask {
        private Ride ride;
        private MessageListener listener;
        private int currentRadiusIndex;
        private ScheduledFuture<?> currentRadiusTask;
        private ScheduledFuture<?> finalTimeoutTask;

        public ProgressiveRideTask(Ride ride, MessageListener listener, int currentRadiusIndex) {
            this.ride = ride;
            this.listener = listener;
            this.currentRadiusIndex = currentRadiusIndex;
        }
    }
}

