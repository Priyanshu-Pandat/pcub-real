package com.pcub.Ride_Service.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public  class RiderConfirmationRequest {
    @NotNull(message = "Confirmation status is required")
    private Boolean confirmed;

    private String reason; // Optional reason if rejected

    public boolean isConfirmed() {
        return false ;
    }
}

