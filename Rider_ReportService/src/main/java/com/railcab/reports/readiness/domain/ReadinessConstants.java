package com.railcab.reports.readiness.domain;

import java.util.Set;

/**
 * Fixed values of the reports module's application-readiness facts (docs/APPLICATION_READINESS.md): service name, stable
 * check ids, message-key layout, the Rider_Web routes that fix a failing check, parameter names and the Rider_UAM
 * application catalogue. In the reports module the {@code productName} of every setup record is the application code.
 * Check ids are never renamed once released (Rider_UAM's profile and alerts refer to them).
 */
public final class ReadinessConstants {

    private ReadinessConstants() {
    }

    /** Value of {@code service} in the report. */
    public static final String SERVICE = "reports";

    /** The Rider_UAM business application catalogue; any other code is NOT_APPLICABLE for every check. */
    public static final Set<String> APPLICATION_CODES = Set.of("PASUPU_KUMKUMA_MATRIMONY_APP", "BESTRIDE_RIDER_APP",
            "FOOD_DELIVER_APP", "ECOMMERCE_APP", "CENTRALISED_WALLET_APP");

    /** Prefix every check id of this service starts with; stripped to build the message key. */
    public static final String CHECK_PREFIX = "REPORTS_";
    public static final String SYSTEM_CONFIGURATION_EXISTS = "REPORTS_SYSTEM_CONFIGURATION_EXISTS";
    public static final String CONNECTION_TESTED = "REPORTS_CONNECTION_TESTED";
    public static final String FORMATS_CONFIGURED = "REPORTS_FORMATS_CONFIGURED";
    public static final String CUSTOM_FIELDS_EXIST = "REPORTS_CUSTOM_FIELDS_EXIST";
    public static final String TEMPLATE_EXISTS = "REPORTS_TEMPLATE_EXISTS";
    public static final String CONFIGURATION_EXISTS = "REPORTS_CONFIGURATION_EXISTS";

    /** Message key layout: {@code readiness.<service>.<camelCaseCheck>.<status lower case>}. */
    public static final String MESSAGE_KEY_ROOT = "readiness";
    public static final String MESSAGE_KEY_SEPARATOR = ".";

    /** Rider_Web list routes of the reports setup screens; {@link #APPLICATION_QUERY} plus the code is appended. */
    public static final String FIX_SYSTEM_CONFIGURATION = "/reports/csearch/SYSTEM_CONFIGURATION";
    public static final String FIX_CUSTOM_FIELDS = "/reports/csearch/REPORTS_CUSTOM_FIELDS";
    public static final String FIX_TEMPLATE = "/reports/csearch/REPORTS_TEMPLATE";
    public static final String FIX_CONFIGURATION = "/reports/csearch/REPORTS_CONFIGURATION";
    public static final String APPLICATION_QUERY = "?application=";

    /** Parameter names (string values only, never personal data or secrets). */
    public static final String PARAM_FORMAT_COUNT = "formatCount";
    public static final String PARAM_FIELD_COUNT = "fieldCount";
    public static final String PARAM_TEMPLATE_COUNT = "templateCount";
    public static final String PARAM_REPORT_COUNT = "reportCount";
    public static final String PARAM_CLOUD_CONNECTION_VERIFIED = "cloudConnectionVerified";
    public static final String PARAM_REASON = "reason";

    /** Values of {@link #PARAM_REASON} on an UNKNOWN check. */
    public static final String REASON_TIMEOUT = "timeout";
    public static final String REASON_ERROR = "error";
    public static final String REASON_BUSY = "busy";
    public static final String REASON_INTERRUPTED = "interrupted";

    /** Names of the facts, used in the WARN log of a fact that could not be read. */
    public static final String FACT_SYSTEM_CONFIGURATION = "systemConfiguration";
    public static final String FACT_CUSTOM_FIELDS = "customFields";
    public static final String FACT_TEMPLATES = "templates";
    public static final String FACT_REPORT_CONFIGURATIONS = "reportConfigurations";

    /** Name prefix of the readiness worker threads. */
    public static final String THREAD_NAME_PREFIX = "reports-readiness-";
}
