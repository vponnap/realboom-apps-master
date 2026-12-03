package com.matrimonial.api.service.sales;

import com.matrimonial.api.service.wallet.WalletConstants;

/**
 * Fixed values of matrimony sales posted to the Wallet-only ledger. The event ids are deterministic, so the same sale always
 * gives the same id: the franchise ledger stores an event once and Wallet keys the SALE journal by it ({@code sale:<eventId>}).
 */
public final class MatrimonySalesConstants {

    private MatrimonySalesConstants() {
    }

    /** {@code MATRIMONY:SALE:<paymentTransactionId>}: a gateway purchase, keyed by its payment as rides are. */
    public static final String GATEWAY_SALE_KEY_PART = "SALE";

    /**
     * {@code MATRIMONY:OFFLINE_SALE:<profileId>}: the offline onboarding fee, one per profile like the old
     * {@code MATRIMONY:OFFLINE_COLLECTION:<profileId>} key, so a profile never gets a second offline sale.
     */
    public static final String OFFLINE_SALE_KEY_PART = "OFFLINE_SALE";

    /**
     * {@code MATRIMONY:SALE_REVERSAL:<refundId>}: the reversal of a refunded sale, one per refund (a payment is refunded at most once),
     * also the franchise ledger's refund event id and, as {@code sale-refund:<eventId>}, Wallet's SALE_REFUND key.
     */
    public static final String SALE_REVERSAL_KEY_PART = "SALE_REVERSAL";

    /** Stored on a reversal while its sale is being posted: it is applied once the sale is POSTED. */
    public static final String WAITING_FOR_SALE = "Waiting for the sale to be posted before reversing it";

    /** Ledger event type (Wallet request type, one {@code SYS_SALES} account each) of a subscription bought through the gateway. */
    public static final String SUBSCRIPTION_EVENT_TYPE = "MATRIMONY_SUBSCRIPTION";

    /** Ledger event type of a credit pack bought through the gateway. */
    public static final String CREDIT_PACK_EVENT_TYPE = "MATRIMONY_CREDIT_PACK";

    /** Ledger event type of the onboarding fee collected offline (same text as the old journal's reference type). */
    public static final String ONBOARDING_FEE_EVENT_TYPE = WalletConstants.ONBOARDING_FEE_REFERENCE_TYPE;

    /**
     * Ledger event type of an agent-added customer's activation (the agent's activation commission, a franchise commission plan
     * event since 2026-11-09; the Wallet's own CUSTOMER_ACTIVATION rule no longer pays it).
     */
    public static final String ACTIVATION_EVENT_TYPE = "MATRIMONY_ACTIVATION";

    /** {@code MATRIMONY:ACTIVATION:<customerUserId>}: the event id of a customer's activation, one per customer. */
    public static final String ACTIVATION_KEY_PART = "ACTIVATION";

    /**
     * Appended to the application code to name the vertical an activation event is posted under when
     * {@code app.sales-journal.activation-vertical} is not set. A vertical of its own keeps the activation share out of the
     * application's sale plan, which would otherwise share the onboarding fee a second time.
     */
    public static final String ACTIVATION_VERTICAL_SUFFIX = "_ACTIVATION";

    /** Part of what OfflinePaymentService stores for a fee an agent collected ({@code <MODE> - <reference> - collected by agent <id>}). */
    public static final String AGENT_COLLECTION_MARKER = " - collected by agent ";

    /** Longest failure text kept on a sale. */
    public static final int MAX_ERROR_LENGTH = 500;

    /** Longest backoff exponent (2^16 x the base is far above any sensible maximum). */
    public static final int MAX_BACKOFF_SHIFT = 16;
}
