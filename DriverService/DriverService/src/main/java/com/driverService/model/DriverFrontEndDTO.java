package com.driverService.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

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

