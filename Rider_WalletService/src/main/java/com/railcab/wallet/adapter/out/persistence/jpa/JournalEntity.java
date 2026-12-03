package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Row of {@code journal}. Only {@code status} ever changes after insert. */
@Entity
@Table(name = "journal")
public class JournalEntity {

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;
    @Enumerated(EnumType.STRING)
    @Column(name = "journal_type", nullable = false, length = 32)
    private JournalType journalType;
    @Column(name = "idempotency_scope", nullable = false, length = 80)
    private String idempotencyScope;
    @Column(name = "idempotency_key", nullable = false, length = 140)
    private String idempotencyKey;
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;
    @Column(name = "app_code", nullable = false, length = 32)
    private String appCode;
    @Column(name = "initiated_by_user_id", nullable = false, length = 80)
    private String initiatedByUserId;
    @Column(name = "initiated_by_role", nullable = false, length = 64)
    private String initiatedByRole;
    @Column(name = "subject_user_id", length = 64)
    private String subjectUserId;
    @Column(name = "reference_type", length = 64)
    private String referenceType;
    @Column(name = "reference_id", length = 128)
    private String referenceId;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private JournalStatus status;
    @Column(name = "reversal_of_journal_id")
    private UUID reversalOfJournalId;
    @Column(name = "related_journal_id")
    private UUID relatedJournalId;
    @Column(name = "correlation_id", length = 100)
    private String correlationId;
    @Column(name = "description", length = 500)
    private String description;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", columnDefinition = "jsonb")
    private Map<String, Object> metadata;
    @Column(name = "total_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount;
    /** ISO 4217 code of {@code total_amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "total_amount_currency", nullable = false, length = 3, updatable = false)
    private String totalAmountCurrency;
    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected JournalEntity() {
    }

    /** @param currency ISO 4217 code written next to every amount of the row */
    static JournalEntity from(Journal j, String currency) {
        JournalEntity e = new JournalEntity();
        e.id = j.id();
        e.tenantId = j.tenantId();
        e.journalType = j.type();
        e.idempotencyScope = j.idempotencyScope();
        e.idempotencyKey = j.idempotencyKey();
        e.requestHash = j.requestHash();
        e.appCode = j.appCode();
        e.initiatedByUserId = j.initiatedByUserId();
        e.initiatedByRole = j.initiatedByRole();
        e.subjectUserId = j.subjectUserId();
        e.referenceType = j.referenceType();
        e.referenceId = j.referenceId();
        e.status = j.status();
        e.reversalOfJournalId = j.reversalOfJournalId();
        e.relatedJournalId = j.relatedJournalId();
        e.correlationId = j.correlationId();
        e.description = j.description();
        e.metadata = j.metadata() == null ? null : new LinkedHashMap<>(j.metadata());
        e.totalAmount = j.totalAmount().value();
        e.totalAmountCurrency = currency;
        e.postedAt = j.postedAt();
        return e;
    }

    Journal toDomain() {
        return new Journal(id, tenantId, journalType, idempotencyScope, idempotencyKey, requestHash, appCode,
                initiatedByUserId, initiatedByRole, subjectUserId, referenceType, referenceId, status,
                reversalOfJournalId, relatedJournalId, correlationId, description,
                metadata == null ? null : new LinkedHashMap<>(metadata), Money.of(totalAmount), postedAt);
    }

    void markReversed() {
        this.status = JournalStatus.REVERSED;
    }
}
