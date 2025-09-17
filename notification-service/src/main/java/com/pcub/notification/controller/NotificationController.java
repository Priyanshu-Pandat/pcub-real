package com.pcub.notification.controller;

import com.pcub.notification.dtos.PushNotificationRequestDto;
import com.pcub.notification.services.NotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notify")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @PostMapping("/send-request")
    public ResponseEntity<String> sendRideRequest(@Valid @RequestBody PushNotificationRequestDto request)  {
        notificationService.sendRideRequest(request);
        return ResponseEntity.ok("Notification sent");
    }

}

