package com.railcab.franchise.application;

import java.math.BigDecimal;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.earnings.WalletEarnings;
import com.railcab.franchise.domain.payout.PayoutRequest;
import com.railcab.franchise.domain.payout.PayoutRequestStore;

/**
 * Payouts. A new payout is asked of the wallet, the only ledger of money (agent earnings, or a franchise's earnings), after Franchise
 * has checked that the person belongs to the franchise and that the payout rule's minimum is met; the wallet checks the settled
 * balance and sends the payout for a second person's approval. The older Franchise payout requests (shadow mode, approval records a
 * decision, nothing is paid) can still be listed and decided.
 */
public interface PayoutUseCase {

    /**
     * What the person asks for: the franchise, which of their shares (OWNER: the franchise's earnings, AGENT: their own agent
     * earnings), the amount in a currency, the application whose clearing account pays it (optional when the franchise has one
     * application) and a note.
     */
    record RequestCommand(String franchiseId, CommissionParty party, BigDecimal amount, String currency, String appCode, String note) {

        public RequestCommand(String franchiseId, CommissionParty party, BigDecimal amount, String currency) {
            this(franchiseId, party, amount, currency, null, null);
        }
    }

    /** The administrator's decision on an older Franchise payout request. */
    enum Decision {
        APPROVE,
        REJECT
    }

    /**
     * Asks the wallet to pay the caller out. The amount must be above zero and at least the payout rule's minimum; the wallet refuses
     * one above the settled earnings less payouts waiting for approval.
     *
     * @param callerToken    the caller's bearer token, which the wallet needs to send the payout for approval in their name
     * @param idempotencyKey makes a repeat answer the same payout (a new one is made when blank)
     * @throws com.railcab.franchise.domain.FranchiseException (INVALID) for a bad amount, party, application or one below the minimum,
     *         (CONFLICT) when the wallet refuses (e.g. above the available balance), (NOT_FOUND) for an unknown franchise or one the
     *         caller has no part in, (FORBIDDEN) for a party the caller is not
     */
    WalletEarnings.Payout request(String tenantId, String callerUserId, String callerToken, String idempotencyKey, RequestCommand command);

    /**
     * Approves or rejects an older Franchise request. Repeating the same decision answers the request unchanged; the opposite decision on
     * a decided request is a conflict. The decider is the caller and cannot be the person the payout is for or the one who asked.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (FORBIDDEN) for the person's own request, (CONFLICT) when already decided
     *         the other way, (NOT_FOUND) for an unknown request
     */
    PayoutRequest decide(String tenantId, String deciderUserId, String id, Decision decision, String note);

    /** The older Franchise payout requests of the organization. */
    Paging.Result<PayoutRequest> list(String tenantId, PayoutRequestStore.Filter filter, Paging.Query page);
}
