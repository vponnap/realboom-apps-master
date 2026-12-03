package com.railcab.franchise.domain.reconciliation;

/** Fixed values of the nightly Franchise-Wallet sale reconciliation. */
public final class ReconciliationConstants {

    /** Who the nightly job acts as in the audit trail (there is no signed-in user). */
    public static final String JOB_ACTOR = "SYSTEM:sale-reconciliation";
    /** Audit subject of a run. */
    public static final String AUDIT_SUBJECT = "SALE_RECONCILIATION_RUN";
    /** Audited when a finished run found sales that do not agree. */
    public static final String AUDIT_MISMATCHED = "SALE_RECONCILIATION_MISMATCHED";
    /** Audited when a run could not finish. */
    public static final String AUDIT_FAILED = "SALE_RECONCILIATION_FAILED";
    /** Share key of a share booked to a role rather than a person ({@code PARTY/-}). */
    public static final String NO_PERSON = "-";
    /** Status of a Wallet SALE journal that was reversed. */
    public static final String WALLET_REVERSED = "REVERSED";
    /** Longest stored difference text and failure reason. */
    public static final int MAX_TEXT = 1000;
    /** Most event ids one lookup in Wallet or the split log asks for. */
    public static final int LOOKUP_BATCH = 100;

    private ReconciliationConstants() {
    }
}
