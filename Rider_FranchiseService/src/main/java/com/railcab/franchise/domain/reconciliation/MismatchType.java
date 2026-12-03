package com.railcab.franchise.domain.reconciliation;

/** How one sale differs between Franchise's split log and Wallet's SALE journal. */
public enum MismatchType {
    /** Franchise split the sale; Wallet has no SALE journal for it. */
    MISSING_IN_WALLET,
    /** Wallet booked a SALE journal; Franchise has no split for it on any day. */
    MISSING_IN_FRANCHISE,
    /** The gross differs, or the sale is reversed on one side only. */
    AMOUNT_DIFFERS,
    /** Same gross, but the shares (party, person, amount) differ. */
    SPLIT_DIFFERS
}
