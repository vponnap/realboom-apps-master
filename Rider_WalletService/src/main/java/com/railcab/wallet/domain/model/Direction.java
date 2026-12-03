package com.railcab.wallet.domain.model;

/** Side of a ledger entry. */
public enum Direction {
    DEBIT,
    CREDIT;

    /** @return the other side */
    public Direction opposite() {
        return this == DEBIT ? CREDIT : DEBIT;
    }
}
