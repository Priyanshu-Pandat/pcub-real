package com.pcub.WebSocket.controller;

import com.pcub.WebSocket.dtos.RiderConfirmationNotificationDto;
import com.pcub.WebSocket.dtos.WebSocketNotificationRequestDTO;
import com.pcub.WebSocket.service.RideSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/notify")
@RequiredArgsConstructor
public class WebSocketNotificationController {

    private final RideSessionService rideSessionService;

    @PostMapping("/send-request")
    public ResponseEntity<String> pushViaWebSocket(@RequestBody WebSocketNotificationRequestDTO request) {
        try {

            rideSessionService.pushRideRequestToDrivers(request);
            return ResponseEntity.ok("Notification sent to drivers");
        } catch (Exception e) {
            log.error("Failed to push ride notification", e);
            return ResponseEntity.internalServerError().body("Error pushing notification");
        }
    }
    @PostMapping("/send-notification")
    ResponseEntity<String> sendRiderConfirmationRequest(  @RequestBody RiderConfirmationNotificationDto request){
        try {
            rideSessionService.pushRideConformReqToRider(request);
            return ResponseEntity.ok("Rider Notified");
        }
        catch (Exception e){
            log.error("Failed to send ride conform notification to Rider  ");
            return ResponseEntity.internalServerError().body("Error to send ride conform notice");
        }
    }
}
