package com.rider.paymentservice.wallet.dto;

import com.rider.paymentservice.shared.money.PositiveMoney;
import com.rider.paymentservice.shared.money.Money;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * @param gateway Optional — RAZORPAY / PAYU / TOUCAN / PINELABS (case-insensitive). Omitted/blank
 *                defaults to app.payment.default-gateway, same as CreatePaymentRequest.gateway.
 */
public record CreateWalletTopupRequest(
        @NotBlank String customerId,
        @NotNull @PositiveMoney Money amount,
        @NotBlank String idempotencyKey,
        String gateway
) {
}
