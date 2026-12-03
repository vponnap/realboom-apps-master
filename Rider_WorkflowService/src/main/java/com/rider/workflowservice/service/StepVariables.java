package com.rider.workflowservice.service;

/** Names of the process variables a step leaves behind, for conditions that read them. */
public final class StepVariables {

    private StepVariables() {
    }

    /**
     * {@code decision_<stepId>}: what that step was completed with. Anything in the step id that is not a letter, digit
     * or underscore becomes an underscore, so the name is always usable in a condition such as
     * {@code ${decision_legalCheck == 'APPROVED' && decision_financeCheck == 'APPROVED'}}.
     */
    public static String decisionName(String taskKey) {
        String safe = taskKey == null ? "" : taskKey.replaceAll("[^A-Za-z0-9_]", "_");
        return "decision_" + safe;
    }
}
