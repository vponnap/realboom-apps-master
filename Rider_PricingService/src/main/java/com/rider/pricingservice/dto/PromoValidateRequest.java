package com.rider.pricingservice.dto;

import com.rider.pricingservice.shared.money.Money;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PromoValidateRequest(
        @NotBlank String code,
        @NotBlank String userId,
        @NotBlank String vehicleType,
        @NotNull Money fareAmount
) {}
