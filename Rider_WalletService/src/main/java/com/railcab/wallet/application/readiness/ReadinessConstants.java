package com.railcab.wallet.application.readiness;

import java.util.Set;

/**
 * Fixed values of the application-readiness facts (docs/APPLICATION_READINESS.md): the service name, the stable check
 * ids, the message-key layout, the Rider_Web routes that fix a failing check, the parameter names and the Rider_UAM
 * application catalogue. Check ids are never renamed once released (Rider_UAM's profile and alerts refer to them).
 */
public final class ReadinessConstants {

    private ReadinessConstants() {
    }

    /** Value of {@code service} in the report. */
    public static final String SERVICE = "wallet";

    /** The Rider_UAM business application catalogue; any other code is NOT_APPLICABLE for every check. */
    public static final Set<String> APPLICATION_CODES = Set.of("PASUPU_KUMKUMA_MATRIMONY_APP", "BESTRIDE_RIDER_APP",
            "FOOD_DELIVER_APP", "ECOMMERCE_APP", "CENTRALISED_WALLET_APP");

    /** Prefix every check id of this service starts with; stripped to build the message key. */
    public static final String CHECK_PREFIX = "WALLET_";
    public static final String APP_REGISTERED = "WALLET_APP_REGISTERED";
    public static final String APP_ENABLED = "WALLET_APP_ENABLED";
    public static final String APP_CAN_ISSUE = "WALLET_APP_CAN_ISSUE";
    public static final String APP_CAN_CONSUME = "WALLET_APP_CAN_CONSUME";
    public static final String TREASURY_CONFIGURED = "WALLET_TREASURY_CONFIGURED";
    public static final String SYSTEM_ACCOUNTS_READY = "WALLET_SYSTEM_ACCOUNTS_READY";

    /** Message key layout: {@code readiness.<service>.<camelCaseCheck>.<status lower case>}. */
    public static final String MESSAGE_KEY_ROOT = "readiness";
    public static final String MESSAGE_KEY_SEPARATOR = ".";

    /** Rider_Web routes that fix a check; {@link #APPLICATION_QUERY} plus the code is appended. */
    /** Apps are registered by the system from UAM applications; no screen fixes them, so there is no fix path. */
    public static final String FIX_APPS = null;
    public static final String FIX_TREASURY = "/wallet/admin/treasury";
    public static final String FIX_SYSTEM_ACCOUNTS = "/wallet/admin/system-accounts";
    public static final String APPLICATION_QUERY = "?application=";

    /** Parameter names (string values only, never personal data or secrets). */
    public static final String PARAM_DISPLAY_NAME = "displayName";
    public static final String PARAM_PRESENT = "present";
    public static final String PARAM_EXPECTED = "expected";
    public static final String PARAM_INACTIVE = "inactive";
    public static final String PARAM_CREATED_ON_DEMAND = "createdOnDemand";
    public static final String PARAM_REASON = "reason";

    /** Values of {@link #PARAM_REASON} on an UNKNOWN check. */
    public static final String REASON_TIMEOUT = "timeout";
    public static final String REASON_ERROR = "error";
    public static final String REASON_BUSY = "busy";
    public static final String REASON_INTERRUPTED = "interrupted";

    /** Names of the facts, used in the WARN log of a fact that could not be read. */
    public static final String FACT_APP = "app";
    public static final String FACT_TREASURY = "treasury";
    public static final String FACT_SYSTEM_ACCOUNTS = "systemAccounts";

    /** Name prefix of the readiness worker threads. */
    public static final String THREAD_NAME_PREFIX = "wallet-readiness-";
}
