package com.railcab.franchise.application;

import java.time.Instant;
import java.util.Optional;

import com.railcab.franchise.domain.attribution.AttributionSource;
import com.railcab.franchise.domain.attribution.CustomerAttribution;

/** Who brought a customer in (docs/FRANCHISE_PLAN.md, step 6): written by the apps, read by the posting path. */
public interface CustomerAttributionUseCase {

    /** An attribution to record; at least one of franchise, agent and referrer. {@code attributedAt} defaults to now. */
    record Command(String applicationCode, String customerUserId, String franchiseId, String agentUserId, String referrerUserId,
                   AttributionSource source, Instant attributedAt) {
    }

    /** What is stored afterwards, and whether this call changed anything (false for a repeat or when every field was already set). */
    record Recorded(CustomerAttribution attribution, boolean changed) {
    }

    /**
     * Records the attribution, or fills the fields still empty on the stored one; a field already set is never moved. Repeating a
     * call changes nothing.
     *
     * @throws com.railcab.franchise.domain.FranchiseException INVALID when it names nobody or a franchise the organization does not have
     */
    Recorded record(String tenantId, Command command);

    Optional<CustomerAttribution> find(String tenantId, String applicationCode, String customerUserId);
}
