package com.railcab.wallet.domain.model;

/** What an alert is about. */
public enum AlertType {
    /** An agent's float is below the organization's limit. */
    LOW_FLOAT,
    /** A single posting at or above the organization's limit. */
    LARGE_TRANSFER,
    /** The nightly ledger check found a mismatch. */
    RECONCILIATION_MISMATCH,
    /** Events for other services could not be delivered. */
    EVENTS_UNDELIVERED,
    /** Sales still waiting for their money (gateway capture, cash handover) longer than the settlement window. */
    STALE_SETTLEMENT
}
