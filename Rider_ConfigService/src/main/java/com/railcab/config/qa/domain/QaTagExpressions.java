package com.railcab.config.qa.domain;

import java.util.regex.Pattern;

/**
 * Checks a Cucumber tag expression before it is sent to Jenkins as the {@code TAGS} parameter. Only tags, the words
 * {@code and}, {@code or}, {@code not} and parentheses are accepted, so nothing else can reach the build.
 */
public final class QaTagExpressions {

    private static final Pattern ALLOWED = Pattern.compile("^[@A-Za-z0-9_.:\\- ()]+$");
    private static final Pattern HAS_TAG = Pattern.compile("@[A-Za-z0-9_][A-Za-z0-9_.:\\-]*");
    private static final Pattern BAD_TAG = Pattern.compile("@(?![A-Za-z0-9_])");

    private QaTagExpressions() {
    }

    /**
     * Whether the expression is acceptable.
     *
     * @param expression the expression, may be null
     * @return true when it is non-blank, at most 300 characters, uses only allowed characters, has balanced
     *         parentheses and names at least one tag
     */
    public static boolean isValid(String expression) {
        if (expression == null || expression.isBlank() || expression.length() > QaConstants.MAX_TAG_EXPRESSION) {
            return false;
        }
        if (!ALLOWED.matcher(expression).matches() || BAD_TAG.matcher(expression).find()
                || !HAS_TAG.matcher(expression).find()) {
            return false;
        }
        int depth = 0;
        for (char c : expression.toCharArray()) {
            if (c == '(') {
                depth++;
            } else if (c == ')' && --depth < 0) {
                return false;
            }
        }
        return depth == 0;
    }
}
