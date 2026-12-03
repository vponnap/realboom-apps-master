package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.model.EarningsPayout;

/**
 * An agent or franchise payout (contract {@code PayoutView}).
 *
 * @param payoutId        payout id
 * @param ownerType       AGENT or FRANCHISE
 * @param ownerId         the agent's user id or the franchise id
 * @param accountType     the earnings account it draws on
 * @param appCode         app whose payout clearing it goes through
 * @param amount          amount
 * @param status          PENDING_APPROVAL, APPROVED, PAID, RETURNED or REJECTED
 * @param note            the requester's note
 * @param requestedBy     the maker
 * @param changeRequestId the Workflow change request reviewing it, if any
 * @param approvedBy      the checker ({@code AUTO} below the approval threshold)
 * @param payoutJournalId the EARNINGS_PAYOUT journal
 * @param returnJournalId the EARNINGS_PAYOUT_RETURN journal
 * @param bankReference   the bank's reference once paid
 * @param statusReason    why it was rejected or returned
 * @param createdAt       when it was asked for
 * @param updatedAt       when it last changed
 * @param replayed        true when this answers a repeat of the same request
 */
public record PayoutView(String payoutId, String ownerType, String ownerId, String accountType, String appCode, MoneyAmount amount,
                         String status, String note, String requestedBy, String changeRequestId, String approvedBy,
                         String payoutJournalId, String returnJournalId, String bankReference, String statusReason, String createdAt,
                         String updatedAt, boolean replayed) {

    /** @return the view of a payout */
    public static PayoutView of(EarningsPayout p, boolean replayed) {
        return new PayoutView(ViewFormat.id(p.id()), p.ownerType().name(), p.ownerId(), p.earningsAccountType().name(), p.appCode(),
                ViewFormat.amount(p.amount()), p.status().name(), p.note(), p.requestedBy(), p.changeRequestId(), p.approvedBy(),
                ViewFormat.id(p.payoutJournalId()), ViewFormat.id(p.returnJournalId()), p.bankReference(), p.statusReason(),
                ViewFormat.time(p.createdAt()), ViewFormat.time(p.updatedAt()), replayed);
    }
}
