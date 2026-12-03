package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.AllocationStatus;
import com.railcab.wallet.domain.model.LotAllocation;
import com.railcab.wallet.domain.model.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code lot_allocation}. {@code seq} is database-generated and gives the creation order. */
@Entity
@Table(name = "lot_allocation")
public class LotAllocationEntity {

    @Id
    private UUID id;
    @Column(name = "seq", insertable = false, updatable = false)
    private Long seq;
    @Column(name = "consume_journal_id", nullable = false)
    private UUID consumeJournalId;
    @Column(name = "lot_id", nullable = false)
    private UUID lotId;
    @Column(name = "hold_id")
    private UUID holdId;
    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;
    /** ISO 4217 code of {@code amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "amount_currency", nullable = false, length = 3, updatable = false)
    private String amountCurrency;
    @Column(name = "refunded_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal refundedAmount;
    /** ISO 4217 code of {@code refunded_amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "refunded_amount_currency", nullable = false, length = 3, updatable = false)
    private String refundedAmountCurrency;
    @Column(name = "consuming_app_code", nullable = false, length = 32)
    private String consumingAppCode;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AllocationStatus status;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LotAllocationEntity() {
    }

    /** @param currency ISO 4217 code written next to every amount of the row */
    static LotAllocationEntity from(LotAllocation a, String currency) {
        LotAllocationEntity e = new LotAllocationEntity();
        e.id = a.id();
        e.consumeJournalId = a.journalId();
        e.lotId = a.lotId();
        e.holdId = a.holdId();
        e.amount = a.amount().value();
        e.refundedAmount = a.refundedAmount().value();
        e.amountCurrency = currency;
        e.refundedAmountCurrency = currency;
        e.consumingAppCode = a.consumingAppCode();
        e.status = a.status();
        e.createdAt = a.createdAt();
        e.updatedAt = a.createdAt();
        return e;
    }

    LotAllocation toDomain() {
        return new LotAllocation(id, consumeJournalId, lotId, holdId, Money.of(amount), Money.of(refundedAmount),
                consumingAppCode, status, createdAt);
    }

    void apply(LotAllocation a, Instant now) {
        this.consumeJournalId = a.journalId();
        this.amount = a.amount().value();
        this.refundedAmount = a.refundedAmount().value();
        this.status = a.status();
        this.updatedAt = now;
    }
}
