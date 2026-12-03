package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;


@Data
public class PaymentRefundRequest {

    /** GATEWAY sends the money back through the provider; MANUAL records one already issued elsewhere. */
    @NotNull
    private DomainEnums.RefundMode mode = DomainEnums.RefundMode.GATEWAY;

    /** Omit to refund the full amount charged. */
    private Money amount;

    @NotBlank
    @Size(max = 1000)
    private String reason;

    /** The provider's own refund id, when recording a MANUAL refund - optional, but worth keeping. */
    @Size(max = 255)
    private String externalReference;
}
