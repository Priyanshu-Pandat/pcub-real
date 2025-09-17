package com.pcub.Ride_Service.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RideFareSummaryResponse {
    private Double baseFare;
    private Double waitTimeFare;
    private Double totalFare;
}
