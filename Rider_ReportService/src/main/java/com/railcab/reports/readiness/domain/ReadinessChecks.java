package com.railcab.reports.readiness.domain;

import static com.railcab.reports.readiness.domain.ReadinessConstants.APPLICATION_QUERY;
import static com.railcab.reports.readiness.domain.ReadinessConstants.CHECK_PREFIX;
import static com.railcab.reports.readiness.domain.ReadinessConstants.MESSAGE_KEY_ROOT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.MESSAGE_KEY_SEPARATOR;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_REASON;
import static com.railcab.reports.readiness.domain.ReadinessConstants.SERVICE;

import java.util.Locale;
import java.util.Map;

/**
 * Builds {@link ReadinessCheck}s in the contract's shape: the message key derived from the check id and status, and the
 * fix path present only for statuses that need fixing (not PASS, not NOT_APPLICABLE). Pure and stateless.
 */
public final class ReadinessChecks {

    private ReadinessChecks() {
    }

    /** @return a PASS check (no fix path) */
    public static ReadinessCheck pass(String id, Map<String, String> params) {
        return new ReadinessCheck(id, ReadinessStatus.PASS, messageKey(id, ReadinessStatus.PASS), params, null);
    }

    /** @return a FAIL check pointing at {@code fixRoute} scoped to the application */
    public static ReadinessCheck fail(String id, String fixRoute, String applicationCode, Map<String, String> params) {
        return new ReadinessCheck(id, ReadinessStatus.FAIL, messageKey(id, ReadinessStatus.FAIL), params,
                fixPath(fixRoute, applicationCode));
    }

    /** @return an UNKNOWN check carrying why it could not be evaluated */
    public static ReadinessCheck unknown(String id, String fixRoute, String applicationCode, String reason) {
        return new ReadinessCheck(id, ReadinessStatus.UNKNOWN, messageKey(id, ReadinessStatus.UNKNOWN),
                Map.of(PARAM_REASON, reason), fixPath(fixRoute, applicationCode));
    }

    /** @return a NOT_APPLICABLE check (no fix path) */
    public static ReadinessCheck notApplicable(String id) {
        return new ReadinessCheck(id, ReadinessStatus.NOT_APPLICABLE, messageKey(id, ReadinessStatus.NOT_APPLICABLE),
                Map.of(), null);
    }

    /**
     * @return {@code readiness.reports.<camelCaseCheck>.<status lower case>}, e.g. {@code REPORTS_TEMPLATE_EXISTS} and
     *         FAIL give {@code readiness.reports.templateExists.fail}
     */
    public static String messageKey(String id, ReadinessStatus status) {
        String check = id.startsWith(CHECK_PREFIX) ? id.substring(CHECK_PREFIX.length()) : id;
        return MESSAGE_KEY_ROOT + MESSAGE_KEY_SEPARATOR + SERVICE + MESSAGE_KEY_SEPARATOR + camelCase(check)
                + MESSAGE_KEY_SEPARATOR + status.name().toLowerCase(Locale.ROOT);
    }

    /** @return the route with {@code ?application=<CODE>} */
    public static String fixPath(String route, String applicationCode) {
        return route + APPLICATION_QUERY + applicationCode;
    }

    private static String camelCase(String upperSnake) {
        StringBuilder out = new StringBuilder(upperSnake.length());
        boolean upperNext = false;
        for (char c : upperSnake.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c == '_') {
                upperNext = out.length() > 0;
            } else {
                out.append(upperNext ? Character.toUpperCase(c) : c);
                upperNext = false;
            }
        }
        return out.toString();
    }
}
