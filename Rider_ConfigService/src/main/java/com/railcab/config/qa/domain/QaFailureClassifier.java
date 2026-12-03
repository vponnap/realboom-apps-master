package com.railcab.config.qa.domain;

import java.util.List;
import java.util.Locale;

/**
 * Sorts a failure message into one of the failure categories of the dashboard. Pure and stateless. The first rule
 * that matches wins, so the more specific causes (the environment, a missing element) come before the general ones.
 */
public final class QaFailureClassifier {

    private record Rule(String category, List<String> fragments) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(QaConstants.CATEGORY_ENVIRONMENT, List.of("connection refused", "connect timed out", "502 bad gateway",
                    "503 service", "bad gateway", "tab crashed", "invalid session id", "session deleted", "unknownhost",
                    "no route to host", "downstream")),
            new Rule(QaConstants.CATEGORY_ELEMENT_NOT_FOUND, List.of("no such element", "nosuchelement", "unable to locate",
                    "element not found", "stale element")),
            new Rule(QaConstants.CATEGORY_TIMEOUT, List.of("timeout", "timed out", "timedout")),
            new Rule(QaConstants.CATEGORY_SCRIPT_ERROR, List.of("chunkloaderror", "failed to fetch dynamically imported module",
                    "loading chunk", "uncaught", "browser console")),
            new Rule(QaConstants.CATEGORY_ASSERTION, List.of("assertionerror", "assertion", "expected", "but was",
                    "to be equal", "should be")));

    private QaFailureClassifier() {
    }

    /**
     * The category of a failure message.
     *
     * @param message the (masked) failure text, may be null
     * @return one of the {@code CATEGORY_*} constants, or {@code null} when there is no message at all
     */
    public static String classify(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String text = message.toLowerCase(Locale.ROOT);
        for (Rule rule : RULES) {
            for (String fragment : rule.fragments()) {
                if (text.contains(fragment)) {
                    return rule.category();
                }
            }
        }
        return QaConstants.CATEGORY_OTHER;
    }
}
