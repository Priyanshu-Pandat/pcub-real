package com.pcub.Ride_Service;

import com.pcub.Ride_Service.dtos.*;
import com.pcub.Ride_Service.modals.ApiResponse;
import com.pcub.Ride_Service.modals.VehicleType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@SpringBootApplication
@EnableFeignClients
public class RideServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(RideServiceApplication.class, args);

	}
	@FeignClient(name = "DRIVER-SERVICE")
	public interface DriverServiceClient {
		@GetMapping("/api/drivers/nearby")
		List<Long> findNearbyDrivers(@RequestParam double lat,
									 @RequestParam double lon,
									 @RequestParam double radiusKm,
									 @RequestParam VehicleType vehicleType);
		@GetMapping("/driver/getDriver")
		ApiResponse<DriverFrontEndDTO> getDriverById(@RequestHeader("X-User-Id") Long driverId);

	}
	@FeignClient(name = "LOCATION-SERVICE")
	public interface LocationServiceClient{
		@GetMapping("/location/resolvePlaceId")
		ResponseEntity<ApiResponse<Map<String, ResolvedLocationDto>>> resolvePlaceIds(
				@RequestParam("sourcePlaceId") String sourcePlaceId,
				@RequestParam("destinationPlaceId") String destinationPlaceId
		);
	}
	@FeignClient(name="NOTIFICATION-SERVICE")
	public interface NotificationServiceClient{

		@PostMapping("/notify/send-request")
		ResponseEntity<String> sendRideRequest( @Valid  @RequestBody PushNotificationRequestDto request);
	}
	@FeignClient(name="WEBSOCKET-SERVICE")
	public interface WebsocketServiceClient{

		@PostMapping("/notify/send-request")
		ResponseEntity<String> pushViaWebSocket(@RequestBody WebSocketNotificationRequestDTO request);
		@PostMapping("/notify/send-notification")
		ResponseEntity<String> sendRiderConfirmationRequest(  @RequestBody RiderConfirmationNotificationDto request);
	}


}
