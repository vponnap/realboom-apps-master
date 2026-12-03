package com.matrimonial.api.service.franchise;

/** Fixed values of the franchise (broker-led) matrimony flow. */
public final class FranchiseMatrimonyConstants {

    /** Largest page of proposals a caller can ask for. */
    public static final int MAX_PAGE_SIZE = 100;

    /** Event type booked to the franchise commission ledger when both families have confirmed the marriage. */
    public static final String MARRIAGE_CONFIRMED_EVENT = "MARRIAGE_CONFIRMED";
    /**
     * How the success fee is paid: in cash to the agent, recorded by hand. The franchise service books it as one Wallet journal
     * from the offline sales account, the agent named as who collected it (docs/OPERATING_MODEL_DESIGN.md, section 6).
     */
    public static final String SUCCESS_FEE_PAYMENT_SOURCE = "OFFLINE";

    /** The ledger event id of a proposal's marriage: the same proposal always gives the same id, so booking twice stores nothing twice. */
    public static final String EVENT_ID_PREFIX = MARRIAGE_CONFIRMED_EVENT + ":";

    /** Internal ledger endpoint of Rider_FranchiseService (service token only). */
    public static final String LEDGER_POSTINGS_PATH = "/api/v1/franchise/internal/ledger/postings";

    /** Internal endpoint that gives back part or all of a posted sale after a refund (service token only). */
    public static final String LEDGER_REVERSALS_PATH = "/api/v1/franchise/internal/ledger/reversals";

    /**
     * The posting answer's {@code responseObject.wallet} value that means a sale sent with a payment was booked as one Wallet
     * SALE journal. Any other value (SALE_REVERSED, SALES_JOURNAL_DISABLED, a commission status, none) means it was not.
     */
    public static final String WALLET_SALE_BOOKED = "SALE_BOOKED";

    /** Internal endpoint of Rider_FranchiseService that records who brought a customer in (service token, X-Tenant-Id). */
    public static final String ATTRIBUTIONS_PATH = "/api/v1/franchise/internal/attributions";

    /** Resilient-caller name of the attribution client. */
    public static final String ATTRIBUTION_CALLER = "franchise-attribution";

    /** How a customer came to be attributed, as the franchise service names it. */
    public static final String ATTRIBUTION_AGENT_CREATED = "AGENT_CREATED";
    public static final String ATTRIBUTION_REFERRAL_CODE = "REFERRAL_CODE";
    public static final String ATTRIBUTION_FRANCHISE_CODE = "FRANCHISE_CODE";

    /** Resilient-caller name of the ledger client. */
    public static final String LEDGER_CALLER = "franchise-ledger";

    /** Longest failure text kept on a proposal. */
    public static final int MAX_ERROR_LENGTH = 500;

    private FranchiseMatrimonyConstants() {
    }
}
