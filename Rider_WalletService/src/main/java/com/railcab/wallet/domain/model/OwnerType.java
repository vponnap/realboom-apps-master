package com.railcab.wallet.domain.model;

/** Who owns a ledger account. */
public enum OwnerType {
    CUSTOMER,
    AGENT,
    SYSTEM,
    /**
     * A franchise (owner id = the franchise id held by Rider_FranchiseService), not a person: its earnings are payable to the
     * franchise's bank account (docs/FRANCHISE_PLAN.md, decision D5).
     */
    FRANCHISE
}
