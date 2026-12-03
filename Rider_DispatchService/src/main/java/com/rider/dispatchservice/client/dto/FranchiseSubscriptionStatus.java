package com.rider.dispatchservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

/**
 * Rider_FranchiseService's answer to "may this driver go online": {@code required} when the organization offers driver subscription
 * plans, {@code active} when the driver's subscription covers now, {@code blockedReason} (DUES_LIMIT, PAYMENT_REFUSED,
 * PLAN_UNAVAILABLE, NO_SUBSCRIPTION, EXPIRED) when not.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FranchiseSubscriptionStatus(boolean required, boolean active, Instant validUntil, String blockedReason) {

    /** @return true when the driver may work: no subscription is needed, or theirs is active */
    public boolean allowsWork() {
        return !required || active;
    }
}
