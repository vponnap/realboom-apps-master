package com.railcab.reports.readiness.domain;

import java.util.Map;

/**
 * One readiness fact.
 *
 * @param id         stable check id, e.g. {@code REPORTS_TEMPLATE_EXISTS}
 * @param status     outcome
 * @param messageKey Rider_Web translation key, {@code readiness.reports.<camelCaseCheck>.<status lower case>}
 * @param params     string parameters of the message (never personal data or secrets); never null
 * @param fixPath    Rider_Web route that fixes the check, with {@code ?application=<CODE>}; null for PASS and
 *                   NOT_APPLICABLE
 */
public record ReadinessCheck(String id, ReadinessStatus status, String messageKey, Map<String, String> params,
        String fixPath) {

    /** Copies the parameters so the check is immutable. */
    public ReadinessCheck {
        params = params == null ? Map.of() : Map.copyOf(params);
    }
}
