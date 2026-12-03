package com.rider.dispatchservice.dispatch.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AcceptOfferRequest {
    @NotBlank
    private String driverId;
}
