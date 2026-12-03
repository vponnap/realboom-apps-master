package com.matrimonial.api.service.payment.gateway;

import com.matrimonial.api.domain.DomainEnums;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.UUID;

/** Development stand-in: approves every payment at once so the purchase flow can be tried without a gateway. Never for production. */
@Slf4j
class DevPaymentGatewayClient implements PaymentGatewayClient {

    @Override
    public DomainEnums.PaymentGatewayType getGatewayType() {
        return DomainEnums.PaymentGatewayType.DEV_LOGGING;
    }

    @Override
    public PaymentSessionResult createPaymentSession(BigDecimal amount, String currency, String description, String correlationId, PaymentCustomerInfo customer) {
        String reference = PaymentGatewayConstants.DEV_REFERENCE_PREFIX + UUID.randomUUID();
        log.info("[payment:dev-mode] Auto-approving {} {} for \"{}\" (correlationId={}, reference={})", amount, currency, description, correlationId, reference);
        return PaymentSessionResult.redirect(reference, null);
    }

    @Override
    public DomainEnums.PaymentStatus fetchPaymentStatus(String gatewayReference) {
        return DomainEnums.PaymentStatus.SUCCEEDED;
    }

    @Override
    public RefundResult refund(String gatewayReference, BigDecimal amount, String currency, String reason) {
        return RefundResult.succeeded(PaymentGatewayConstants.DEV_REFUND_REFERENCE_PREFIX + UUID.randomUUID());
    }
}
