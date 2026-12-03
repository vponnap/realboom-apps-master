package com.rider.dispatchservice.dispatch.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DeclineOfferRequest {
    @NotBlank
    private String driverId;
    private String reason;
}
