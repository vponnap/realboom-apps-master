package com.railcab.franchise.domain.reconciliation;

/** Where one organization's nightly sale reconciliation of one day stands. */
public enum ReconciliationRunStatus {
    /** Claimed by an instance; its lease says until when. */
    RUNNING,
    /** Every sale of the day agrees in Franchise and Wallet. */
    MATCHED,
    /** At least one sale of the day does not agree. */
    MISMATCHED,
    /** The check could not finish (Wallet down, for example); retried the next night. */
    FAILED
}
