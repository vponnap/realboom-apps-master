package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Data;

import java.time.Instant;

/** Query params for the ops payment console - every field optional, absent means "don't filter on this". */
@Data
public class OpsPaymentSearchRequest {
    private String profileId;
    private DomainEnums.PaymentStatus status;
    private DomainEnums.PaymentTransactionType type;
    private DomainEnums.PaymentGatewayType gatewayType;

    /** Inclusive lower bound on when the payment started, as an ISO-8601 instant. */
    private Instant createdFrom;

    /** Exclusive upper bound. */
    private Instant createdTo;
}
