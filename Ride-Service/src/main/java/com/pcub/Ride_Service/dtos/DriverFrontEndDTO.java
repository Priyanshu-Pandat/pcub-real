package com.pcub.Ride_Service.dtos;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;



@Data
@AllArgsConstructor
@NoArgsConstructor
public class DriverFrontEndDTO {
    private String fullName;
    private String profilePhoto;
    private String RcNumber;
    private String vehicleName;
    private String phoneNumber;
}

