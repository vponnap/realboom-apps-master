package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class RefundResponse {
    private String id;
    private String paymentTransactionId;
    /** Amount {code, value} (the currency is inside; the separate currency field is gone). */
    private Money amount;
    private DomainEnums.RefundStatus status;
    private String issuedByUserId;
    private String reason;
    private String gatewayReference;

    /** What the reversal did to the customer's entitlement, in plain words. */
    private String entitlementOutcome;

    private String failureReason;
    private Instant createdAt;
}
