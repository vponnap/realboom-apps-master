package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.adapter.out.persistence.PersistenceSql;
import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.PendingSalesSummary;
import com.railcab.wallet.domain.model.SettlementStatus;
import com.railcab.wallet.domain.port.JournalRepository;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL adapter of {@link JournalRepository}. Inserting a journal also maintains the per-app projection
 * {@code app_ledger_summary} in the same transaction. The journal row is flushed immediately so that a duplicate
 * idempotency key surfaces as a {@code DataIntegrityViolationException} at once.
 */
@Component
public class JournalJpaAdapter implements JournalRepository {

    private final JournalJpaRepository journals;
    private final LedgerEntryJpaRepository entries;
    private final JdbcTemplate jdbc;
    private final EntityManager entityManager;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public JournalJpaAdapter(JournalJpaRepository journals, LedgerEntryJpaRepository entries, JdbcTemplate jdbc,
                             EntityManager entityManager, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.journals = journals;
        this.entries = entries;
        this.jdbc = jdbc;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<Journal> findByKey(String tenantId, String scope, String idempotencyKey) {
        return journals.findByKey(tenantId, scope, idempotencyKey).map(JournalEntity::toDomain);
    }

    @Override
    public Optional<Journal> findById(UUID id) {
        return journals.findById(id).map(JournalEntity::toDomain);
    }

    @Override
    public void insert(Journal journal, List<LedgerEntry> lines) {
        // persist (not save): ids are assigned, so Spring Data's save would merge and SELECT first
        entityManager.persist(JournalEntity.from(journal, currency));
        entityManager.flush();
        lines.forEach(line -> entityManager.persist(LedgerEntryEntity.from(line, currency)));
        for (LedgerEntry e : lines) {
            BigDecimal credit = e.direction() == Direction.CREDIT ? e.amount().value() : BigDecimal.ZERO;
            BigDecimal debit = e.direction() == Direction.DEBIT ? e.amount().value() : BigDecimal.ZERO;
            jdbc.update(PersistenceSql.SUMMARY_UPSERT, e.accountId(), e.appCode(), credit, debit,
                    JdbcValues.ts(e.postedAt()), currency, currency);
        }
    }

    @Override
    public List<LedgerEntry> entries(UUID journalId) {
        return entries.findByJournalId(journalId).stream().map(LedgerEntryEntity::toDomain).toList();
    }

    @Override
    public void markReversed(UUID journalId) {
        journals.findById(journalId).orElseThrow(() -> new IllegalStateException("Journal " + journalId + " vanished"))
                .markReversed();
    }

    @Override
    public Money sumPostedTotals(String tenantId, JournalType type, String initiatedByUserId, Instant since) {
        return Money.of(journals.sumTotals(tenantId, type, initiatedByUserId, JournalStatus.POSTED, since));
    }

    @Override
    public Money sumRefunds(UUID originalJournalId) {
        return Money.of(journals.sumRelated(originalJournalId, JournalType.REFUND));
    }

    @Override
    public boolean existsPosted(String tenantId, JournalType type, String subjectUserId, String appCode) {
        return journals.existsFor(tenantId, type, subjectUserId, appCode, JournalStatus.POSTED);
    }

    @Override
    public Money offlineSalesHeldBy(String tenantId, String appCode, String collectorUserId) {
        java.math.BigDecimal held = jdbc.queryForObject(com.railcab.wallet.adapter.out.persistence.PersistenceSql.OFFLINE_HELD_BY,
                java.math.BigDecimal.class, tenantId, appCode, collectorUserId);
        return Money.of(held == null ? java.math.BigDecimal.ZERO : held);
    }

    @Override
    public Optional<Journal> findPostedByRelated(UUID relatedJournalId, JournalType type) {
        return journals.findRelated(relatedJournalId, type, JournalStatus.POSTED).map(JournalEntity::toDomain);
    }

    @Override
    public Optional<Journal> findPostedByReference(String tenantId, JournalType type, String referenceId) {
        return journals.findByReference(tenantId, type, referenceId, JournalStatus.POSTED).stream().findFirst()
                .map(JournalEntity::toDomain);
    }

    @Override
    public List<Journal> findAllByRelated(UUID relatedJournalId, JournalType type) {
        return journals.findAllRelated(relatedJournalId, type).stream().map(JournalEntity::toDomain).toList();
    }

    @Override
    public Optional<Journal> findReversalOf(UUID journalId) {
        return journals.findReversal(journalId).map(JournalEntity::toDomain);
    }

    @Override
    public Optional<Journal> findLatestByReference(String tenantId, JournalType type, String referenceId) {
        return journals.findAllByReference(tenantId, type, referenceId).stream().findFirst().map(JournalEntity::toDomain);
    }

    @Override
    public Optional<SettlementStatus> settlementStatus(UUID journalId) {
        flushIfInTransaction();
        List<String> found = jdbc.queryForList(PersistenceSql.SETTLEMENT_STATUS, String.class, journalId);
        return found.isEmpty() || found.get(0) == null ? Optional.empty() : Optional.of(SettlementStatus.valueOf(found.get(0)));
    }

    @Override
    public void setSettlement(UUID journalId, SettlementStatus status, Instant settledAt) {
        flushIfInTransaction();
        jdbc.update(PersistenceSql.SETTLEMENT_SET, status.name(), JdbcValues.ts(settledAt), journalId);
    }

    @Override
    public boolean moveSettlement(UUID journalId, SettlementStatus from, SettlementStatus to, Instant at) {
        flushIfInTransaction();
        return jdbc.update(PersistenceSql.SETTLEMENT_MOVE, to.name(), JdbcValues.ts(at), journalId, from.name()) == 1;
    }

    /**
     * The settlement columns are written with JDBC next to the JPA-managed journal row: pending JPA changes (a REVERSED status) are
     * flushed first so the two never overwrite each other. Outside a transaction there is nothing pending to flush.
     */
    private void flushIfInTransaction() {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            entityManager.flush();
        }
    }

    @Override
    public List<PendingSalesSummary> pendingSalesBefore(Instant cutoff, int limit) {
        return jdbc.query(PersistenceSql.PENDING_SALES_BEFORE, (rs, n) -> new PendingSalesSummary(rs.getString("tenant_id"),
                rs.getString("app_code"), rs.getLong("n"), Money.of(rs.getBigDecimal("total")),
                JdbcValues.instant(rs, "oldest")), JdbcValues.ts(cutoff), limit);
    }

    @Override
    public List<com.railcab.wallet.domain.model.PendingCashSale> pendingCashSales(int limit) {
        return jdbc.query(PersistenceSql.PENDING_CASH_SALES, (rs, n) -> new com.railcab.wallet.domain.model.PendingCashSale(
                rs.getString("tenant_id"), rs.getObject("id", java.util.UUID.class), rs.getString("reference_id"),
                rs.getString("subject_user_id"), Money.of(rs.getBigDecimal("dues")), JdbcValues.instant(rs, "posted_at")), limit);
    }
}
