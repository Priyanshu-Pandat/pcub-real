package com.pcub.notification.services;

import com.google.firebase.messaging.*;
import com.pcub.notification.dtos.PushNotificationRequestDto;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final FirebaseMessaging firebaseMessaging;

    public boolean sendRideRequest(PushNotificationRequestDto request) {
        try {


            AndroidConfig androidConfig = AndroidConfig.builder()
                    .setPriority(AndroidConfig.Priority.HIGH)
                    .setNotification(AndroidNotification.builder()
                            .setSound("ring_ring")
                            .setChannelId("ride_requests1")
                            .setPriority(AndroidNotification.Priority.HIGH)
                            .setVisibility(AndroidNotification.Visibility.PUBLIC)
                            .setClickAction("RIDE_REQUEST_SCREEN")
                            .build())
                    .build();
            log.info("✅ Sending to FCM Token: [{}]", request.getTargetToken());
            String pickup = request.getPickupAddress() != null ? request.getPickupAddress() : "Unknown Pickup";
            String drop = request.getDropAddress() != null ? request.getDropAddress() : "Unknown Drop";
            String fare = request.getFare() != null ? request.getFare() : "0";
            String eta = request.getEta() != null ? request.getEta() : "--";
            String pickupLat = String.valueOf(request.getPickupLat());
            String pickupLng = String.valueOf(request.getPickupLng());
             String dropLat = String.valueOf(request.getDropLat());
            String dropLng = String.valueOf(request.getDropLng());

            Message message = Message.builder()
                    .setToken(request.getTargetToken())
                    .setNotification(Notification.builder()
                            .setTitle("New Ride Request")
                            .setBody("From: " + pickup + "\nTo: " + drop +
                                    "\nFare: ₹" + fare + " | ETA: " + eta)
                            .build())
                    .putData("ride_id", request.getRideId())
                    .putData("fare", fare)
                    .putData("eta", eta)
                    .putData("pickupLat",pickupLat)
                    .putData("pickupLng",pickupLng)
                    .putData("dropLat",dropLat)
                    .putData("dropLng",dropLng)
                    .putData("pickup_address", pickup)
                    .putData("drop_address", drop)
                    .setAndroidConfig(androidConfig)
                    .build();
             String response = firebaseMessaging.send(message);
             log.info("the etA value is :{}",request.getEta());
             log.info("✅ Ride push sent: FCM response = {}", response);
             return true;

        }
        catch (FirebaseMessagingException e) {
            if ("registration-token-not-registered".equals(e.getMessagingErrorCode().name())) {
                log.warn("❌ Invalid or expired FCM token for driver: {}", request.getDriverId());
                // TODO: remove token from Redis here if needed
            }
            log.error("🔥 FCM send error: {}", e.getMessage());
            return false;

        }
        catch (Exception ex) {
            log.error("🔥 Unexpected FCM error: {}", ex.getMessage(), ex);
            return false;
        }
    }
}
