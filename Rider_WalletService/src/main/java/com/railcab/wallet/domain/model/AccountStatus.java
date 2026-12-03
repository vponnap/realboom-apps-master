package com.railcab.wallet.domain.model;

/** Lifecycle state of a ledger account. FROZEN blocks new spending and loading (see {@link JournalType#blockedWhenFrozen()}). */
public enum AccountStatus {
    ACTIVE,
    FROZEN,
    CLOSED
}
