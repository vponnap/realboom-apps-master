package com.railcab.franchise.application;

import java.util.Map;

import com.railcab.franchise.domain.commission.CommissionParty;

/**
 * Prepares a sale posting before it is shared: its event type must be in the catalog, and the AGENT and REFERRER the caller did not
 * name are taken from the customer's attribution (docs/FRANCHISE_PLAN.md, steps 5 and 6).
 */
public interface PostingPartiesUseCase {

    /**
     * What a posting carries that matters here. {@code franchiseId} is the franchise of the sale (null: company-run);
     * {@code customerUserId} is optional.
     */
    record Sale(String tenantId, String applicationCode, String eventType, String franchiseId, String customerUserId) {
    }

    /**
     * Checks the event type and fills {@code refs} in place. A party the caller named is never replaced. The attributed agent is
     * used only on a franchise sale and only when the attribution names no franchise or the sale's own franchise (an agent is never
     * paid from another franchise's sale); the attributed referrer is used on any sale.
     *
     * @throws com.railcab.franchise.domain.eventtype.UnknownEventTypeException when the catalog does not know the event type
     */
    void complete(Sale sale, Map<CommissionParty, String> refs);
}
