package com.railcab.franchise.domain.attribution;

import java.time.Instant;
import java.util.Objects;

import com.railcab.franchise.domain.BlankText;

/**
 * Who brought a customer of an application in, within one organization (docs/FRANCHISE_PLAN.md, decision D6): the franchise, the
 * agent and the referrer. Each of the three is set once: a later attribution only fills what is still empty, so the first agent to
 * bring a customer keeps them and a repeated or a late call (a backfill, a retried sign-up) never moves a customer.
 */
public record CustomerAttribution(String tenantId, String applicationCode, String customerUserId, String franchiseId, String agentUserId,
                                  String referrerUserId, AttributionSource source, Instant attributedAt, Instant updatedAt) {

    public CustomerAttribution {
        franchiseId = BlankText.toNull(franchiseId);
        agentUserId = BlankText.toNull(agentUserId);
        referrerUserId = BlankText.toNull(referrerUserId);
    }

    /** This attribution with the other's people filled in where this one has none; the first source and time stay. */
    public CustomerAttribution filledFrom(CustomerAttribution later, Instant now) {
        CustomerAttribution merged = new CustomerAttribution(tenantId, applicationCode, customerUserId,
                franchiseId != null ? franchiseId : later.franchiseId,
                agentUserId != null ? agentUserId : later.agentUserId,
                referrerUserId != null ? referrerUserId : later.referrerUserId,
                source, attributedAt, updatedAt);
        return merged.samePeople(this) ? this : new CustomerAttribution(merged.tenantId, merged.applicationCode, merged.customerUserId,
                merged.franchiseId, merged.agentUserId, merged.referrerUserId, source, attributedAt, now);
    }

    /** True when both name the same franchise, agent and referrer. */
    public boolean samePeople(CustomerAttribution other) {
        return Objects.equals(franchiseId, other.franchiseId) && Objects.equals(agentUserId, other.agentUserId)
                && Objects.equals(referrerUserId, other.referrerUserId);
    }

    /** True when it names nobody at all. */
    public boolean empty() {
        return franchiseId == null && agentUserId == null && referrerUserId == null;
    }

}
