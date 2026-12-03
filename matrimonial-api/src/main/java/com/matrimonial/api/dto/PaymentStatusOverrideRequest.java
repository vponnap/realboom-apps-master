package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Manually forcing a payment's outcome - see OpsPaymentService.overrideStatus for why the reason is mandatory. */
@Data
public class PaymentStatusOverrideRequest {

    @NotNull
    private DomainEnums.PaymentStatus status;

    @NotBlank
    @Size(max = 1000)
    private String reason;
}
