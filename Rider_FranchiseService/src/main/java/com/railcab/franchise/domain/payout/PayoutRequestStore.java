package com.railcab.franchise.domain.payout;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;

/** Port to the payout requests of an organization; every call is limited to that organization. */
public interface PayoutRequestStore {

    /** Which requests to list; every part is optional. */
    record Filter(PayoutStatus status, String franchiseId, String partyUserId) {
    }

    /** Saves a new request (status REQUESTED). */
    PayoutRequest insert(PayoutRequest request);

    Optional<PayoutRequest> find(String tenantId, String id);

    /**
     * Makes the decision only if the request is still REQUESTED.
     *
     * @return false when it was no longer REQUESTED (somebody decided first) or does not exist
     */
    boolean decide(String tenantId, String id, PayoutStatus decision, String decidedBy, String note, Instant at);

    /** Requests newest first (stable on id), one page. */
    Paging.Result<PayoutRequest> list(String tenantId, Filter filter, Paging.Query page);

    /** The sum of the person's requests that still hold their money back: REQUESTED and APPROVED. */
    BigDecimal reservedTotal(String tenantId, String franchiseId, CommissionParty party, String partyUserId, String currency);

    /**
     * Takes a lock that lasts until the surrounding transaction ends, so two requests of the same person cannot both pass the
     * balance check. Call it inside a transaction.
     */
    void lockPerson(String tenantId, String franchiseId, String partyUserId);
}
