package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code ledger_entry}: append-only (the database also rejects UPDATE and DELETE). */
@Entity
@Immutable
@Table(name = "ledger_entry")
public class LedgerEntryEntity {

    @Id
    private UUID id;
    @Column(name = "journal_id", nullable = false)
    private UUID journalId;
    @Column(name = "account_id", nullable = false)
    private UUID accountId;
    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 6)
    private Direction direction;
    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;
    /** ISO 4217 code of {@code amount} (V17); written on insert, never changed afterwards. */
    @Column(name = "amount_currency", nullable = false, length = 3, updatable = false)
    private String amountCurrency;
    @Column(name = "app_code", nullable = false, length = 32)
    private String appCode;
    @Column(name = "balance_after", nullable = false, precision = 18, scale = 2)
    private BigDecimal balanceAfter;
    /** ISO 4217 code of {@code balance_after} (V17); written on insert, never changed afterwards. */
    @Column(name = "balance_after_currency", nullable = false, length = 3, updatable = false)
    private String balanceAfterCurrency;
    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    protected LedgerEntryEntity() {
    }

    /** @param currency ISO 4217 code written next to every amount of the row */
    static LedgerEntryEntity from(LedgerEntry e, String currency) {
        LedgerEntryEntity row = new LedgerEntryEntity();
        row.id = e.id();
        row.journalId = e.journalId();
        row.accountId = e.accountId();
        row.direction = e.direction();
        row.amount = e.amount().value();
        row.appCode = e.appCode();
        row.balanceAfter = e.balanceAfter().value();
        row.amountCurrency = currency;
        row.balanceAfterCurrency = currency;
        row.postedAt = e.postedAt();
        return row;
    }

    LedgerEntry toDomain() {
        return new LedgerEntry(id, journalId, accountId, direction, Money.of(amount), appCode, Money.of(balanceAfter),
                postedAt);
    }
}
