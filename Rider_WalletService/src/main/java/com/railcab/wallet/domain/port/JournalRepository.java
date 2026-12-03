package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.PendingSalesSummary;
import com.railcab.wallet.domain.model.SettlementStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Journals and their (append-only) entries. */
public interface JournalRepository {

    /** @return the journal posted with this idempotency key, if any */
    Optional<Journal> findByKey(String tenantId, String scope, String idempotencyKey);

    /** @return the journal, if it exists */
    Optional<Journal> findById(UUID id);

    /**
     * Inserts a journal and its entries. A second journal with the same tenant, scope and key violates a unique
     * constraint (the caller then replays the first one).
     */
    void insert(Journal journal, List<LedgerEntry> entries);

    /** @return the entries of a journal */
    List<LedgerEntry> entries(UUID journalId);

    /** Marks a POSTED journal as REVERSED. */
    void markReversed(UUID journalId);

    /** @return sum of the totals of POSTED journals of a type started by a user since a moment */
    Money sumPostedTotals(String tenantId, JournalType type, String initiatedByUserId, Instant since);

    /** @return sum of the totals of the refunds of an original journal */
    Money sumRefunds(UUID originalJournalId);

    /** @return true when a POSTED journal of this type exists for this subject user and app in the tenant */
    boolean existsPosted(String tenantId, JournalType type, String subjectUserId, String appCode);

    /**
     * @return the offline sales cash one agent still holds for one application: what their POSTED offline sales put into
     *         SYS_OFFLINE_SALES[app] less what their POSTED sale refunds and handovers took out (zero when none)
     */
    Money offlineSalesHeldBy(String tenantId, String appCode, String collectorUserId);

    /** @return the POSTED journal of a type whose related journal is {@code relatedJournalId}, if any */
    Optional<Journal> findPostedByRelated(UUID relatedJournalId, JournalType type);

    /** @return the POSTED journal of a type with this reference id in the tenant (a SALE by its event id), if any */
    Optional<Journal> findPostedByReference(String tenantId, JournalType type, String referenceId);

    /** @return every journal of a type whose related journal is {@code relatedJournalId} (the refunds of a sale), oldest first */
    List<Journal> findAllByRelated(UUID relatedJournalId, JournalType type);

    /** @return the REVERSAL journal of a journal, if it was reversed */
    Optional<Journal> findReversalOf(UUID journalId);

    /** @return the latest journal of a type with this reference id in the tenant, whatever its status (a cancelled sale too) */
    Optional<Journal> findLatestByReference(String tenantId, JournalType type, String referenceId);

    /** @return the settlement status of a SALE journal; empty for other journals */
    Optional<SettlementStatus> settlementStatus(UUID journalId);

    /** Records the settlement status of a SALE journal just posted ({@code settledAt} null while PENDING). */
    void setSettlement(UUID journalId, SettlementStatus status, Instant settledAt);

    /**
     * Moves a SALE journal from one settlement status to another, only when it is still in {@code from}.
     *
     * @return false when it was not (another request moved it first)
     */
    boolean moveSettlement(UUID journalId, SettlementStatus from, SettlementStatus to, Instant at);

    /** @return the POSTED sales still PENDING that were posted before {@code cutoff}, per organization and app, oldest first */
    List<PendingSalesSummary> pendingSalesBefore(Instant cutoff, int limit);

    /** @return POSTED CASH sales still PENDING (every organization), oldest first, at most {@code limit} */
    List<com.railcab.wallet.domain.model.PendingCashSale> pendingCashSales(int limit);
}
