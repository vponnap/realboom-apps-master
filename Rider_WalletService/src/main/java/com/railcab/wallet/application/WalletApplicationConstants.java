package com.railcab.wallet.application;

/** Fixed values of the application layer: event names, metadata keys, lease names. */
public final class WalletApplicationConstants {

    private WalletApplicationConstants() {
    }

    /** Source service stamped on every event (origin of NMS notifications). */
    public static final String SOURCE_SERVICE = "rider-wallet";
    /** Event (and Kafka topic) written for every posted journal. */
    public static final String EVENT_JOURNAL_POSTED = "wallet-journal-posted";
    /** Event written for every admin business action, with before/after. */
    public static final String EVENT_ADMIN_ACTION = "wallet-admin-action";
    /** Event written when reconciliation finds a mismatch. */
    public static final String EVENT_RECONCILIATION_ALERT = "wallet-reconciliation-alert";

    /** SQLSTATE Postgres raises when lock_timeout (or NOWAIT) expires. */
    public static final String SQLSTATE_LOCK_NOT_AVAILABLE = "55P03";
    /** Message of the BUSY error: a lock wait expired and nothing was posted. */
    public static final String BUSY_MESSAGE = "Another request for this account is being processed, please retry shortly";

    /**
     * Open lots read per query when a posting draws credits oldest-first. Reading stops as soon as the lots read cover
     * the amount, so a wallet with many small lots (a driver's ride earnings) is not loaded whole under its lock.
     */
    public static final int LOT_FETCH_BATCH = 20;

    /** Idempotency scope shared by internal (service-token) callers. */
    public static final String SERVICE_SCOPE = "SERVICE";
    /** Role recorded for internal callers. */
    public static final String SERVICE_ROLE = "SERVICE";
    /** Prefix of the initiator id of internal callers. */
    public static final String SERVICE_INITIATOR_PREFIX = "SERVICE:";
    /** Separator of the canonical request string that is hashed for idempotency. */
    public static final String HASH_SEPARATOR = "|";
    /** Hash algorithm of the canonical request. */
    public static final String HASH_ALGORITHM = "SHA-256";
    /** Longest accepted Idempotency-Key. */
    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;
    /** Shortest accepted customer lookup query. */
    public static final int MIN_LOOKUP_QUERY_LENGTH = 5;
    /** Largest page size of any list. */
    public static final int MAX_PAGE_SIZE = 100;
    /** Default page size. */
    public static final int DEFAULT_PAGE_SIZE = 20;

    // ---- metadata and event payload keys ----
    public static final String KEY_SOURCE_SYSTEM = "sourceSystem";
    public static final String KEY_SOURCE_REF = "sourceRef";
    public static final String KEY_PAYMENT_ID = "paymentId";
    public static final String KEY_REFUND_ID = "refundId";
    public static final String KEY_FRANCHISE_ID = "franchiseId";
    /** Metadata of a FRANCHISE_AGENT_ALLOCATION journal: the agent's franchise membership. */
    public static final String KEY_MEMBER_ID = "memberId";
    /** Description of a FRANCHISE_AGENT_ALLOCATION journal; the franchise id follows. */
    public static final String FRANCHISE_ALLOCATION_DESCRIPTION = "Franchise wallet allocation from franchise ";
    /** Metadata of a FRANCHISE_COMMISSION journal: one entry per share (who, which party, how much, which plan). */
    public static final String KEY_FRANCHISE_SHARES = "shares";
    public static final String KEY_USER_ID = "userId";
    public static final String KEY_PARTY = "party";
    /** The franchise ledger's party reference of a share: the person's user id. */
    public static final String KEY_PARTY_REF = "partyRef";
    public static final String KEY_AMOUNT = "amount";
    public static final String KEY_PLAN_ID = "planId";
    public static final String KEY_PLAN_VERSION = "planVersion";
    /** Description of a FRANCHISE_COMMISSION journal; the franchise event id follows. */
    public static final String FRANCHISE_COMMISSION_DESCRIPTION = "Franchise commission for event ";
    public static final String KEY_REASON = "reason";
    public static final String KEY_NOTE = "note";
    public static final String KEY_BEFORE = "before";
    public static final String KEY_AFTER = "after";
    public static final String KEY_BALANCE = "balance";
    public static final String KEY_CREDIT_LIMIT = "creditLimit";
    public static final String KEY_STATUS = "status";
    public static final String KEY_ACCOUNT_ID = "accountId";
    public static final String KEY_DIRECTION = "direction";
    public static final String KEY_AGENT_USER_ID = "agentUserId";
    public static final String KEY_COLLECTOR_USER_ID = "collectorUserId";
    public static final String KEY_RECIPIENT_COUNT = "recipientCount";
    public static final String KEY_PAYEE_USER_ID = "payeeUserId";
    public static final String KEY_PAYEE_AMOUNT = "payeeAmount";
    public static final String KEY_PLATFORM_FEE = "platformFee";
    /** Journal metadata of a driver earnings posting: the driver, the dues recovered by it and the earnings used for a fee. */
    public static final String KEY_DRIVER_USER_ID = "driverUserId";
    /** Part of a ride settlement's fingerprint when the driver is paid into earnings, so the two forms of one call never match. */
    public static final String EARNINGS_FINGERPRINT = "toEarnings";
    public static final String KEY_DUES_RECOVERED = "duesRecovered";
    public static final String KEY_EARNINGS_USED = "earningsUsed";
    public static final String KEY_DUES_ADDED = "duesAdded";
    public static final String RIDE_CASH_SALE_DESCRIPTION = "Cash ride ";
    public static final String RIDE_GATEWAY_SALE_DESCRIPTION = "Ride paid online ";
    public static final String DRIVER_PAYOUT_DESCRIPTION = "Payout ";
    /** Description of a PROMOTION_CREDIT journal, followed by the promotion and its event id. */
    public static final String PROMOTION_CREDIT_DESCRIPTION = "Promotion ";
    public static final String DRIVER_PAYOUT_RETURN_DESCRIPTION = "Returned payout ";
    /** Journal metadata and description of a SALE. */
    public static final String KEY_SALE_SOURCE = "source";
    public static final String KEY_SALE_GROSS = "gross";
    public static final String KEY_SALE_SHARES = "shares";
    public static final String SALE_DESCRIPTION = "Sale ";
    /** The business event type of a v2 sale request (docs/FRANCHISE_PLAN.md step 5), empty when the caller sent none. */
    public static final String KEY_SALE_EVENT_TYPE = "eventType";
    /** SALE journal metadata: how a CASH sale reached the provider (CASH or UPI to their own UPI id); empty when not given. */
    public static final String KEY_SALE_CHANNEL = "channel";
    /** Whether the sale was booked PENDING (its earnings parked) or SETTLED. */
    public static final String KEY_SETTLEMENT = "settlement";
    /** Journal metadata and description of a SALE_SETTLEMENT. */
    public static final String KEY_SALE_JOURNAL_ID = "saleJournalId";
    public static final String SALE_SETTLEMENT_DESCRIPTION = "Sale settled ";
    /** Journal metadata of an EARNINGS_PAYOUT and its return: whose earnings (AGENT or FRANCHISE) and which one. */
    public static final String KEY_PAYOUT_OWNER_TYPE = "ownerType";
    public static final String KEY_PAYOUT_OWNER_ID = "ownerId";

    /** Journal metadata and description of a SALE_REFUND. */
    public static final String KEY_SALE_EVENT_ID = "saleEventId";
    public static final String KEY_REFUND_EVENT_ID = "refundEventId";
    public static final String KEY_REFUND_AMOUNT = "amount";
    public static final String SALE_REFUND_DESCRIPTION = "Sale refunded ";
    public static final String DRIVER_EARNINGS_TRANSFER_DESCRIPTION = "Ride earnings moved to the payout balance";
    public static final String KEY_TRANSFERRED_LOTS = "transferredLots";
    /** Drivers one earnings-transfer run moves at most. */
    public static final int MAX_EARNINGS_TRANSFER_BATCH = 100;
    public static final String EARNINGS_TRANSFER_KEY_PREFIX = "earnings-transfer:";
    /** Organizations one scheduled earnings-transfer pass looks at, at most. */
    public static final int MAX_EARNINGS_TRANSFER_TENANTS = 1000;
    /** Who the scheduled earnings transfer acts as (a service caller, so its keys are the internal endpoint's keys). */
    public static final String EARNINGS_TRANSFER_JOB_USER = "SERVICE:earnings-transfer-job";
    /** Correlation id prefix of a scheduled earnings-transfer pass. */
    public static final String EARNINGS_TRANSFER_CORRELATION_PREFIX = "earnings-transfer-job:";
    /** Most shares one sale may have (one per commission party). */
    public static final int MAX_SALE_SHARES = 16;
    /** Most events one sale lookup may ask for. */
    public static final int MAX_SALE_LOOKUPS = 100;
    /** Most SALE journals one window lookup returns (a page of Rider_FranchiseService's nightly reconciliation). */
    public static final int MAX_SALE_WINDOW_PAGE = 500;
    /** Longest window one SALE window lookup may cover. */
    public static final java.time.Duration MAX_SALE_WINDOW = java.time.Duration.ofDays(2);
    /** Most people one distribution may pay in a single request. */
    public static final int MAX_DISTRIBUTION_RECIPIENTS = 100;
    public static final String KEY_FUNDING_SOURCE = "fundingSource";
    public static final String KEY_LINK_ID = "linkId";
    public static final String KEY_HOLD_ID = "holdId";
    public static final String KEY_CAPTURED = "captured";
    public static final String KEY_RELEASED = "released";
    public static final String KEY_ORIGINAL_JOURNAL_ID = "originalJournalId";
    public static final String KEY_ORIGINAL_JOURNAL_TYPE = "originalJournalType";
    public static final String KEY_EXPIRED = "expired";
    public static final String KEY_SOURCE_SERVICE = "sourceService";
    public static final String KEY_EVENT_CODE = "eventCode";
    public static final String KEY_JOURNAL_ID = "journalId";
    public static final String KEY_JOURNAL_TYPE = "journalType";
    public static final String KEY_APP_CODE = "appCode";
    public static final String KEY_SUBJECT_USER_ID = "subjectUserId";
    public static final String KEY_INITIATED_BY_USER_ID = "initiatedByUserId";
    public static final String KEY_INITIATED_BY_ROLE = "initiatedByRole";
    public static final String KEY_TOTAL_AMOUNT = "totalAmount";
    public static final String KEY_REFERENCE_TYPE = "referenceType";
    public static final String KEY_REFERENCE_ID = "referenceId";
    public static final String KEY_REVERSAL_OF = "reversalOfJournalId";
    public static final String KEY_POSTED_AT = "postedAt";
    public static final String KEY_CORRELATION_ID = "correlationId";
    public static final String KEY_ACTION = "action";
    public static final String KEY_TARGET_TYPE = "targetType";
    public static final String KEY_TARGET_ID = "targetId";
    public static final String KEY_ACTOR_USER_ID = "actorUserId";
    public static final String KEY_ACTOR_ROLE = "actorRole";
    public static final String KEY_OCCURRED_AT = "occurredAt";
    public static final String KEY_RUN_ID = "runId";
    public static final String KEY_MISMATCH_COUNT = "mismatchCount";
    public static final String KEY_MISMATCHES = "mismatches";

    // ---- admin action names (wallet-admin-action) ----
    public static final String ACTION_CREDIT_LIMIT = "AGENT_CREDIT_LIMIT_SET";
    public static final String ACTION_ACCOUNT_STATUS = "ACCOUNT_STATUS_SET";
    public static final String ACTION_APP_CREATE = "WALLET_APP_CREATED";
    public static final String ACTION_APP_UPDATE = "WALLET_APP_UPDATED";
    public static final String ACTION_LINK_REASSIGN = "AGENT_LINK_REASSIGNED";
    public static final String ACTION_LINK_END = "AGENT_LINK_ENDED";
    public static final String TARGET_ACCOUNT = "ACCOUNT";
    public static final String TARGET_APP = "WALLET_APP";
    public static final String TARGET_LINK = "AGENT_LINK";

    // ---- scheduler lease names ----
    public static final String LOCK_RECONCILIATION = "wallet-reconciliation";
    public static final String LOCK_HOLD_EXPIRY = "wallet-hold-expiry";
    public static final String LOCK_OUTBOX_RELAY = "wallet-outbox-relay";
    public static final String LOCK_EARNINGS_TRANSFER = "wallet-earnings-transfer";
    public static final String LOCK_APP_REGISTRATION = "wallet-app-registration";
    public static final String LOCK_SETTLEMENT_REPORT = "wallet-settlement-report";
    public static final String LOCK_CASH_SALE_SETTLEMENT = "wallet-cash-sale-settlement";

    // ---- cash sale settlement ----
    /** Most PENDING cash sales read per run (oldest first). */
    public static final int CASH_SALE_SETTLEMENT_BATCH = 500;
    /** Idempotency key of a settlement, the same one Payment uses for gateway sales: {@code sale-settle:<eventId>}. */
    public static final String SALE_SETTLE_KEY_PREFIX = "sale-settle:";
    /** Correlation id of a settlement made by the cash job. */
    public static final String CASH_SETTLEMENT_CORRELATION_PREFIX = "cash-sale-settlement:";

    // ---- automatic wallet-app registration ----
    /** Longest app code and display name the {@code wallet_app} columns hold. */
    public static final int APP_CODE_MAX = 32;
    public static final int APP_DISPLAY_NAME_MAX = 100;
    /** Most unknown codes remembered as "UAM does not list this" before the memory is cleared. */
    public static final int APP_MISS_CACHE_MAX = 200;

    // ---- reconciliation mismatch kinds ----
    public static final String MISMATCH_SYSTEM_ERROR = "RECONCILIATION_ERROR";

    /** Longest error text stored on an outbox row. */
    public static final int MAX_OUTBOX_ERROR_LENGTH = 300;

    // ---- journal reference types ----
    /** Reference type recorded on a cash handover confirmed by an administrator. */
    public static final String REFERENCE_CASH_HANDOVER = "CASH_HANDOVER";
    /** Reference type recorded on a posting that resolves a dispute. */
    public static final String REFERENCE_DISPUTE = "DISPUTE";

    // ---- agent link admin actions ----
    public static final String LINK_ACTION_REASSIGN = "REASSIGN";
    public static final String LINK_ACTION_END = "END";

    // ---- agent account selector (my wallet: float or earnings) ----
    public static final String ACCOUNT_SELECTOR_EARNINGS = "EARNINGS";
    public static final String ACCOUNT_SELECTOR_FLOAT = "FLOAT";

    // ---- cash handover ----
    /** Most cash handover requests returned in one list. */
    public static final int CASH_HANDOVER_LIST_LIMIT = 100;
    /** Prefix of the settlement posting key; the rest is the handover id. */
    public static final String CASH_HANDOVER_KEY_PREFIX = "handover-";

    // ---- disputes ----
    public static final int DISPUTE_LIST_LIMIT = 200;
    public static final int DISPUTE_MAX_TEXT = 500;
    /** Prefix of the resolution posting key; the rest is the dispute id. */
    public static final String DISPUTE_KEY_PREFIX = "dispute-";

    // ---- period close ----
    public static final int PERIOD_CLOSE_LIST_LIMIT = 100;
    public static final int PERIOD_CLOSE_MAX_NOTE = 500;

    // ---- treasury ----
    public static final int TREASURY_MOVEMENT_LIMIT = 50;
    public static final int TREASURY_MAX_NOTE = 500;

    // ---- team movement ----
    /** Most people (the manager and their whole team) one team-movement report covers. */
    public static final int TEAM_MAX_PEOPLE = 1000;
}
