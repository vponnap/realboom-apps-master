package com.matrimonial.api.service.payment.gateway;

import com.matrimonial.api.domain.DomainEnums;

import java.math.BigDecimal;

/** How this app takes and returns money. Real processing happens in Rider_PaymentService; see {@link PaymentGatewayClientResolver}. */
public interface PaymentGatewayClient {

    /** The gateway this client stands for, recorded on each transaction. */
    DomainEnums.PaymentGatewayType getGatewayType();

    PaymentSessionResult createPaymentSession(BigDecimal amount, String currency, String description, String correlationId, PaymentCustomerInfo customer);

    DomainEnums.PaymentStatus fetchPaymentStatus(String gatewayReference);

    /** Returns a result the payment service accepted or throws; never reports success for a refund that did not happen. */
    RefundResult refund(String gatewayReference, BigDecimal amount, String currency, String reason);
}
