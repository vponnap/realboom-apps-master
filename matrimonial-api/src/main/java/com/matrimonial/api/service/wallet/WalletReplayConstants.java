package com.matrimonial.api.service.wallet;

import java.util.regex.Pattern;

/** Fixed values of the wallet replay tool (see docs/WALLET_REPLAY_RUNBOOK.md). */
public final class WalletReplayConstants {

    private WalletReplayConstants() {
    }

    /** Most ids one request may name, so a replay stays reviewable and bounded. */
    public static final int MAX_IDS_PER_KIND = 50;

    public static final String KIND_OFFLINE_COLLECTION = "OFFLINE_COLLECTION";
    public static final String KIND_REFERRAL_REWARD = "REFERRAL_REWARD";

    /** What OfflinePaymentService stores for an agent collection: {@code <MODE> - <reference> - collected by agent <userId>}. */
    public static final Pattern AGENT_COLLECTION_REFERENCE =
            Pattern.compile("^([A-Z_]+) - .* - collected by agent (\\S+)$", Pattern.DOTALL);

    public static final String IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT";
    /** Why a collection is not replayed: it was booked as an OFFLINE sale (app.sales-journal), which has its own retry. */
    public static final String POSTED_AS_SALE_NOTE =
            "This collection was booked as an OFFLINE sale (MATRIMONY:OFFLINE_SALE:<profileId>); the old journal is never posted for it";
    public static final String AUDIT_DETAILS = "Wallet replay %s %s: %s (key %s)";
}
