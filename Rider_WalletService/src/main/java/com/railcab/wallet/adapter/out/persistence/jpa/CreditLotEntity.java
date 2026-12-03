package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.LotSourceType;
import com.railcab.wallet.domain.model.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code credit_lot}. {@code seq} is database-generated and only used for FIFO ordering. */
@Entity
@Table(name = "credit_lot")
public class CreditLotEntity {

    @Id
    private UUID id;
    @Column(name = "seq", insertable = false, updatable = false)
    private Long seq;
    @Column(name = "customer_account_id", nullable = false)
    private UUID customerAccountId;
    @Column(name = "source_journal_id", nullable = false)
    private UUID sourceJournalId;
    @Column(name = "source_app_code", nullable = false, length = 32)
    private String sourceAppCode;
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private LotSourceType sourceType;
    @Column(name = "source_agent_id", length = 64)
    private String sourceAgentId;
    @Column(name = "original_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal originalAmount;
    /** ISO 4217 code of {@code original_amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "original_amount_currency", nullable = false, length = 3, updatable = false)
    private String originalAmountCurrency;
    @Column(name = "remaining_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal remainingAmount;
    /** ISO 4217 code of {@code remaining_amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "remaining_amount_currency", nullable = false, length = 3, updatable = false)
    private String remainingAmountCurrency;
    @Column(name = "expires_at")
    private Instant expiresAt;
    @Version
    @Column(name = "version", nullable = false)
    private long version;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CreditLotEntity() {
    }

    /** @param currency ISO 4217 code written next to every amount of the row */
    static CreditLotEntity from(CreditLot lot, String currency) {
        CreditLotEntity e = new CreditLotEntity();
        e.id = lot.id();
        e.customerAccountId = lot.customerAccountId();
        e.sourceJournalId = lot.sourceJournalId();
        e.sourceAppCode = lot.sourceAppCode();
        e.sourceType = lot.sourceType();
        e.sourceAgentId = lot.sourceAgentId();
        e.originalAmount = lot.originalAmount().value();
        e.remainingAmount = lot.remainingAmount().value();
        e.originalAmountCurrency = currency;
        e.remainingAmountCurrency = currency;
        e.expiresAt = lot.expiresAt();
        e.createdAt = lot.createdAt();
        e.updatedAt = lot.createdAt();
        return e;
    }

    CreditLot toDomain() {
        return new CreditLot(id, customerAccountId, sourceJournalId, sourceAppCode, sourceType, sourceAgentId,
                Money.of(originalAmount), Money.of(remainingAmount), expiresAt, createdAt);
    }

    void applyRemaining(Money remaining, Instant now) {
        this.remainingAmount = remaining.value();
        this.updatedAt = now;
    }
}
