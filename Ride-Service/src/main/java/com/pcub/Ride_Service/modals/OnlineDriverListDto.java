package com.pcub.Ride_Service.modals;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class OnlineDriverListDto {
   private Long driverId;
     private double distance;
    private  String fcmToken;
    private double lat;
    private double lng;
}
