package com.railcab.wallet.application;

/**
 * Fixed values of agent and franchise payouts (docs/FRANCHISE_PLAN.md step 9): the Workflow subject and callback, the signed
 * action, posting key prefixes and limits. The action and callback fields are part of requests already stored by the approval
 * process, so they never change.
 */
public final class PayoutConstants {

    private PayoutConstants() {
    }

    /** Subject type of a payout change request in Rider_WorkflowService. */
    public static final String PAYOUT_SUBJECT_TYPE = "WALLET_EARNINGS_PAYOUT";
    /** Path the approval process calls back on once a payout is approved (appended to the callback base URL). */
    public static final String PAYOUT_APPLY_PATH = "/api/v1/wallet/internal/payouts/approvals/apply";
    /** Signed fields naming whose earnings are paid out (owner type and id). */
    public static final String FIELD_OWNER_TYPE = "ownerType";
    public static final String FIELD_OWNER_ID = "ownerId";
    /** The signed action of a payout approval. */
    public static final String ACTION_PAYOUT = "PAYOUT";
    /** Posting key of a payout's EARNINGS_PAYOUT journal (+ payout id) and of its return (+ payout id). */
    public static final String PAYOUT_KEY_PREFIX = "payout:";
    public static final String PAYOUT_RETURN_KEY_PREFIX = "payout-return:";
    /** Request-hash label of a payout request. */
    public static final String HASH_LABEL = "EARNINGS_PAYOUT_REQUEST";
    /** Who approved a payout below the approval threshold. */
    public static final String AUTO_APPROVER = "AUTO";
    /** Reason signed for a payout requested without a note. */
    public static final String NO_NOTE = "-";
    /** Longest note, reason and bank reference stored. */
    public static final int MAX_TEXT = 500;
    public static final int MAX_BANK_REFERENCE = 128;
}
