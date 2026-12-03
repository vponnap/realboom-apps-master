package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.EarningsPayout;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.PayoutStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Agent and franchise payout requests (V20 {@code earnings_payout}). Every status change is conditional on the current status. */
public interface PayoutRepository {

    /** One page of payouts and how many there are in all. */
    record Page(List<EarningsPayout> content, long total) {
    }

    /** Inserts a new payout. @return false when the requester already used this key (nothing is written) */
    boolean insert(EarningsPayout payout);

    /** @return the payout, if it exists */
    Optional<EarningsPayout> findById(UUID id);

    /** @return the payout a requester asked for under this key in the organization, if any */
    Optional<EarningsPayout> findByKey(String tenantId, String requestedBy, String idempotencyKey);

    /**
     * @return what is reserved against an owner's settled earnings: payouts waiting for approval, and approved ones whose
     *         journal is not written yet
     */
    Money reserved(String tenantId, OwnerType ownerType, String ownerId);

    /** Records the change request reviewing a payout. */
    void setChangeRequest(UUID id, String changeRequestId, Instant at);

    /** Removes a payout that could not be sent for approval (no money moved, nothing else refers to it). */
    void delete(UUID id);

    /** PENDING_APPROVAL to APPROVED. @return false when it was not PENDING_APPROVAL */
    boolean claimApproval(UUID id, String approvedBy, Instant at);

    /** Records the EARNINGS_PAYOUT journal of an APPROVED payout. */
    void setPayoutJournal(UUID id, UUID journalId, Instant at);

    /** APPROVED back to PENDING_APPROVAL when its posting was refused (only while it has no journal). */
    void revertApproval(UUID id, Instant at);

    /** APPROVED (with its journal) to PAID. @return false when it was not */
    boolean markPaid(UUID id, String bankReference, Instant at);

    /** APPROVED or PAID to RETURNED with the return journal. @return false when it was neither */
    boolean markReturned(UUID id, UUID returnJournalId, String reason, Instant at);

    /** PENDING_APPROVAL to REJECTED. @return false when it was not PENDING_APPROVAL */
    boolean reject(UUID id, String reason, Instant at);

    /** @return the organization's payouts, newest first, optionally of one owner and status */
    Page page(String tenantId, OwnerType ownerType, String ownerId, PayoutStatus status, int page, int size);
}
