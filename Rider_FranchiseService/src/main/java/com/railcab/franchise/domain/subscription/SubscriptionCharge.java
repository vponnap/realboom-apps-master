package com.railcab.franchise.domain.subscription;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One charged period: the sale booked from the driver's earnings ({@code eventId}) and its cashback, due on {@code cashbackDueOn}
 * (the Asia/Kolkata day after the charge) and credited by the platform.
 */
public record SubscriptionCharge(String id, String tenantId, String subscriptionId, String driverUserId, String franchiseId, String planId,
                                 LocalDate periodStart, LocalDate periodEnd, BigDecimal amount, String currency, BigDecimal cashbackAmount,
                                 String eventId, ChargeStatus status, LocalDate cashbackDueOn, CashbackStatus cashbackStatus,
                                 Instant cashbackCreditedAt, Instant createdAt, Instant chargedAt) {

    /** @return the event id of this charge's cashback */
    public String cashbackEventId() {
        return SubscriptionRules.cashbackEventId(subscriptionId, periodStart);
    }
}
