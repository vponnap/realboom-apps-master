package com.railcab.wallet.domain.model;

/** State of a journal. A REVERSED journal stays in the ledger; its REVERSAL journal mirrors it. */
public enum JournalStatus {
    POSTED,
    REVERSED
}
