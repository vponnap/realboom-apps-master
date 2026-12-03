package com.railcab.franchise.domain.commission;

/** Who operated a sale booked to the ledger (docs/OPERATING_MODEL_DESIGN.md, section 4). */
public enum SaleOperatorType {
    /** A franchise operated it; the entry names the franchise. */
    FRANCHISE,
    /** The organization ran it itself (company-run); the entry has no franchise. */
    ORGANIZATION;

    /** The operator of a sale with this franchise id: none means the organization. */
    public static SaleOperatorType of(String franchiseId) {
        return franchiseId == null || franchiseId.isBlank() ? ORGANIZATION : FRANCHISE;
    }
}
