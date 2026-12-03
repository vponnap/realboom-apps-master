package com.railcab.franchise.domain.earnings;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.railcab.franchise.domain.Paging;

/**
 * Port to Rider_WalletService, the only ledger of money: an agent's earnings (wallet account AGENT_EARNINGS) and a franchise's
 * (FRANCHISE_EARNINGS), each with a pending twin holding sales whose money has not arrived yet, and the payouts drawn from them.
 * Franchise keeps its own ledger only as a split log; every balance a person sees comes from here.
 *
 * <p>Every method may throw {@code DownstreamUnavailableException} when the wallet cannot answer (shown as 503): an outage is never
 * answered with an empty balance or list. A wallet refusal is a {@link com.railcab.franchise.domain.FranchiseException} of the
 * matching kind.
 */
public interface WalletEarnings {

    /**
     * What an owner has earned.
     *
     * @param settled   payable earnings (the money arrived)
     * @param pending   earnings of sales whose money has not arrived yet, not payable
     * @param reserved  payouts asked for and not yet paid
     * @param available what a new payout may ask for: settled less reserved
     */
    record Balance(EarningsOwnerType ownerType, String ownerId, String currency, BigDecimal settled, BigDecimal pending,
                   BigDecimal reserved, BigDecimal available) {
    }

    /** One line of an earnings account (or of its pending twin). */
    record Entry(String entryId, String journalId, String journalType, String direction, BigDecimal amount, String currency,
                 String appCode, String postedAt, String description, String referenceType, String referenceId, String journalStatus) {
    }

    /** A payout as the wallet keeps it. */
    record Payout(String payoutId, EarningsOwnerType ownerType, String ownerId, String appCode, BigDecimal amount, String currency,
                  String status, String note, String statusReason, String bankReference, String createdAt, boolean replayed) {
    }

    /** What is asked to be paid out, on behalf of the signed-in person whose token the wallet sends for approval. */
    record PayoutAsk(String appCode, BigDecimal amount, String currency, String note) {
    }

    Balance balance(String tenantId, EarningsOwnerType ownerType, String ownerId);

    /** Entries of the payable account ({@link EarningsState#AVAILABLE}) or of its pending twin, newest first; days are inclusive. */
    Paging.Result<Entry> entries(String tenantId, EarningsOwnerType ownerType, String ownerId, EarningsState state, LocalDate from,
                                 LocalDate to, Paging.Query page);

    Paging.Result<Payout> payouts(String tenantId, EarningsOwnerType ownerType, String ownerId, Paging.Query page);

    /**
     * Asks the wallet for a payout of the caller's agent earnings or of a franchise's earnings. The wallet checks the settled balance,
     * reserves it and sends the payout for a second person's approval (maker-checker), so it needs the caller's own token.
     *
     * @param callerToken    the signed-in person's bearer token (the maker)
     * @param idempotencyKey the key that makes a repeat answer the same payout
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when the wallet refuses, e.g. above the available balance
     */
    Payout requestPayout(String tenantId, EarningsOwnerType ownerType, String ownerId, String callerToken, String idempotencyKey,
                         PayoutAsk ask);
}
