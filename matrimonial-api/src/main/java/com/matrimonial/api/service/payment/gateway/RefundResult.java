package com.matrimonial.api.service.payment.gateway;

import com.matrimonial.api.domain.DomainEnums;

/** Outcome of a refund the payment service accepted. A refund it refused is an exception, never a FAILED result. */
public record RefundResult(String gatewayReference, DomainEnums.RefundStatus status) {

    public static RefundResult succeeded(String gatewayReference) {
        return new RefundResult(gatewayReference, DomainEnums.RefundStatus.SUCCEEDED);
    }

    public static RefundResult pending(String gatewayReference) {
        return new RefundResult(gatewayReference, DomainEnums.RefundStatus.PENDING);
    }
}
