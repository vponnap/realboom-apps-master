package com.railcab.config.qa.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaValidationException;

/** The filters of the endpoint inventory, checked and normalised (blank becomes null, the method is upper-cased). */
public final class QaEndpointQuery {

    private QaEndpointQuery() {
    }

    /**
     * Builds a checked filter.
     *
     * @param tested     {@code true} or {@code false}, may be blank
     * @param documented {@code true} or {@code false}, may be blank
     * @throws QaValidationException listing every wrong value
     */
    public static QaEndpointFilter of(String module, String subModule, String method, String tested, String documented, String q) {
        List<String> problems = new ArrayList<>();
        String m = blankToNull(method) == null ? null : method.strip().toUpperCase(Locale.ROOT);
        if (m != null && !QaConstants.HTTP_METHODS.contains(m)) {
            problems.add("method: must be one of " + String.join(", ", QaConstants.METHOD_ORDER));
        }
        Boolean t = bool(tested, "tested", problems);
        Boolean d = bool(documented, "documented", problems);
        String text = blankToNull(q);
        if (text != null && text.length() > QaConstants.MAX_QUERY_LENGTH) {
            problems.add("q: at most " + QaConstants.MAX_QUERY_LENGTH + " characters");
        }
        if (!problems.isEmpty()) {
            throw new QaValidationException(problems);
        }
        return new QaEndpointFilter(blankToNull(module), blankToNull(subModule), m, t, d, text);
    }

    private static Boolean bool(String value, String field, List<String> problems) {
        String v = blankToNull(value);
        if (v == null) {
            return null;
        }
        if ("true".equalsIgnoreCase(v) || "false".equalsIgnoreCase(v)) {
            return Boolean.parseBoolean(v);
        }
        problems.add(field + ": must be true or false");
        return null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
