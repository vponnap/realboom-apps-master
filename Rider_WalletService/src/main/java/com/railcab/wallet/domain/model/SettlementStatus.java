package com.railcab.wallet.domain.model;

/**
 * Whether the money of a SALE has arrived (docs/FRANCHISE_PLAN.md, decision D7). A sale paid from the wallet or recorded offline
 * is SETTLED when it is booked; a gateway or cash sale whose shares went to pending accounts is PENDING until a SALE_SETTLEMENT
 * journal moves them (SETTLED) or the sale is cancelled and reversed (CANCELLED). Only SALE journals carry it.
 */
public enum SettlementStatus {
    PENDING,
    SETTLED,
    CANCELLED
}
