package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.Hold;
import com.railcab.wallet.domain.model.HoldStatus;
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

/** Row of {@code wallet_hold}. */
@Entity
@Table(name = "wallet_hold")
public class HoldEntity {

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;
    @Column(name = "customer_account_id", nullable = false)
    private UUID customerAccountId;
    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;
    @Column(name = "app_code", nullable = false, length = 32)
    private String appCode;
    @Column(name = "reference_type", nullable = false, length = 64)
    private String referenceType;
    @Column(name = "reference_id", nullable = false, length = 128)
    private String referenceId;
    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;
    /** ISO 4217 code of {@code amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "amount_currency", nullable = false, length = 3, updatable = false)
    private String amountCurrency;
    @Column(name = "captured_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal capturedAmount;
    /** ISO 4217 code of {@code captured_amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "captured_amount_currency", nullable = false, length = 3, updatable = false)
    private String capturedAmountCurrency;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private HoldStatus status;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "hold_journal_id", nullable = false)
    private UUID holdJournalId;
    @Column(name = "close_journal_id")
    private UUID closeJournalId;
    @Version
    @Column(name = "version", nullable = false)
    private long version;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HoldEntity() {
    }

    /** @param currency ISO 4217 code written next to every amount of the row */
    static HoldEntity from(Hold h, String currency) {
        HoldEntity e = new HoldEntity();
        e.id = h.id();
        e.tenantId = h.tenantId();
        e.customerAccountId = h.customerAccountId();
        e.userId = h.userId();
        e.appCode = h.appCode();
        e.referenceType = h.referenceType();
        e.referenceId = h.referenceId();
        e.amount = h.amount().value();
        e.capturedAmount = h.capturedAmount().value();
        e.amountCurrency = currency;
        e.capturedAmountCurrency = currency;
        e.status = h.status();
        e.expiresAt = h.expiresAt();
        e.holdJournalId = h.holdJournalId();
        e.closeJournalId = h.closeJournalId();
        e.createdAt = h.createdAt();
        e.updatedAt = h.createdAt();
        return e;
    }

    Hold toDomain() {
        return new Hold(id, tenantId, customerAccountId, userId, appCode, referenceType, referenceId, Money.of(amount),
                Money.of(capturedAmount), status, expiresAt, holdJournalId, closeJournalId, createdAt);
    }

    void apply(Hold h, Instant now) {
        this.capturedAmount = h.capturedAmount().value();
        this.status = h.status();
        this.closeJournalId = h.closeJournalId();
        this.updatedAt = now;
    }
}
