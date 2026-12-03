package com.rider.admin.payment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** One step of a payment's lifecycle. {@code stageName} mirrors {@code toState} for the older UI contract. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentTransitionView(
        String stageName,
        String fromState,
        String toState,
        String source,
        String reason,
        String transitionedAt
) {
}
