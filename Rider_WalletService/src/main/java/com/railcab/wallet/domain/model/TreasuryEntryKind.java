package com.railcab.wallet.domain.model;

/** What a treasury movement is. */
public enum TreasuryEntryKind {
    /** The budget was increased. */
    ALLOCATION,
    /** The budget was decreased by an administrator. */
    REMOVAL,
    /** A grant used part of the budget. */
    ISSUE
}
