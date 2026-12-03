package com.railcab.config.qa.domain;

/** Validates test set requests and the tags of a portal-started run. Pure and stateless. */
public final class QaTestSetValidator {

    private QaTestSetValidator() {
    }

    /**
     * Checks a test set create or update.
     *
     * @throws QaValidationException when the name, workspace, suite, tag expression or description is invalid
     */
    public static void validate(String name, String workspace, String suite, String tagExpression, String description) {
        QaProblems p = new QaProblems();
        if (name == null || name.isBlank() || name.strip().length() < QaConstants.MIN_TEST_SET_NAME
                || name.strip().length() > QaConstants.MAX_TEST_SET_NAME) {
            p.add("name: required, " + QaConstants.MIN_TEST_SET_NAME + " to " + QaConstants.MAX_TEST_SET_NAME + " characters");
        }
        if (workspace == null || !QaConstants.WORKSPACES.contains(workspace)) {
            p.add("workspace: must be UI or API");
        }
        if (suite == null || !QaConstants.SUITES.contains(suite)) {
            p.add("suite: must be REGRESSION, SMOKE or OTHER");
        }
        if (!QaTagExpressions.isValid(tagExpression)) {
            p.add("tagExpression: must be a Cucumber tag expression such as @regression and not @slow (at most "
                    + QaConstants.MAX_TAG_EXPRESSION + " characters)");
        }
        if (description != null && description.length() > QaConstants.MAX_TEST_SET_DESCRIPTION) {
            p.add("description: at most " + QaConstants.MAX_TEST_SET_DESCRIPTION + " characters");
        }
        p.throwIfAny();
    }

    /**
     * Checks what a portal-started run needs.
     *
     * @throws QaValidationException when the workspace, suite, environment or tag expression is invalid
     */
    public static void validateTrigger(String workspace, String suite, String environment, String tagExpression) {
        QaProblems p = new QaProblems();
        if (workspace == null || !QaConstants.WORKSPACES.contains(workspace)) {
            p.add("workspace: must be UI or API");
        }
        if (suite == null || !QaConstants.SUITES.contains(suite)) {
            p.add("suite: must be REGRESSION, SMOKE or OTHER");
        }
        if (environment == null || !QaConstants.TRIGGER_ENVIRONMENTS.contains(environment)) {
            p.add("environment: must be one of " + QaConstants.TRIGGER_ENVIRONMENT_LIST);
        }
        if (!QaTagExpressions.isValid(tagExpression)) {
            p.add("tagExpression: must be a Cucumber tag expression such as @regression and not @slow");
        }
        p.throwIfAny();
    }
}
