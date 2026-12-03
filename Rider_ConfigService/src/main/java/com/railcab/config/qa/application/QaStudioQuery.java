package com.railcab.config.qa.application;

import java.util.ArrayList;
import java.util.List;

import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaValidationException;

/** The filters of the studio case list, checked and normalised (blank becomes null). */
public final class QaStudioQuery {

    private QaStudioQuery() {
    }

    /**
     * Builds a checked filter.
     *
     * @param enabled {@code true} or {@code false}, may be blank
     * @throws QaValidationException listing every wrong value
     */
    public static QaStudioCaseFilter of(String module, String subModule, String suite, String enabled, String q) {
        List<String> problems = new ArrayList<>();
        String st = blankToNull(suite);
        if (st != null && !QaConstants.STUDIO_SUITES.contains(st)) {
            problems.add("suite: must be REGRESSION or SMOKE");
        }
        String flag = blankToNull(enabled);
        Boolean on = null;
        if (flag != null) {
            if ("true".equalsIgnoreCase(flag) || "false".equalsIgnoreCase(flag)) {
                on = Boolean.parseBoolean(flag);
            } else {
                problems.add("enabled: must be true or false");
            }
        }
        String text = blankToNull(q);
        if (text != null && text.length() > QaConstants.MAX_QUERY_LENGTH) {
            problems.add("q: at most " + QaConstants.MAX_QUERY_LENGTH + " characters");
        }
        if (!problems.isEmpty()) {
            throw new QaValidationException(problems);
        }
        return new QaStudioCaseFilter(blankToNull(module), blankToNull(subModule), st, on, text);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
