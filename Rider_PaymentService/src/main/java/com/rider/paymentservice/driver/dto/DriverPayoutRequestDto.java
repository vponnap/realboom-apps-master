package com.rider.paymentservice.driver.dto;

import com.rider.paymentservice.shared.money.PositiveMoney;
import com.rider.paymentservice.shared.money.Money;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import jakarta.validation.constraints.Digits;

public record DriverPayoutRequestDto(
        @NotNull @PositiveMoney Money amount,
        @NotBlank String accountHolderName,
        @NotBlank String accountNumber,
        @NotBlank String ifscCode,
        String bankName
) {
}
