package com.rider.onboardingservice.service;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Picks the form answers a review flow may route on and names them {@code answer_<key>}. */
final class WorkflowAnswerVariables {


    private WorkflowAnswerVariables() {
    }

    /**
     * The listed answers (comma separated field keys), as text, number or true/false only; anything else (a file id, a
     * list, an object, a missing or blank answer) is left out. Keys that are not plain identifiers are ignored, since
     * they could not be written in a condition.
     */
    static Map<String, Object> from(Map<String, Object> answers, String keys) {
        Map<String, Object> variables = new HashMap<>();
        if (answers == null || keys == null || keys.isBlank()) {
            return variables;
        }
        Set<String> wanted = Arrays.stream(keys.split(",")).map(String::trim)
                .filter(k -> k.matches("[A-Za-z_][A-Za-z0-9_]*")).collect(Collectors.toSet());
        for (String key : wanted) {
            Object value = answers.get(key);
            if (value instanceof String text && !text.isBlank()) {
                variables.put("answer_" + key, text.trim().length() > OnboardingConstants.MAX_WORKFLOW_VARIABLE_TEXT ? text.trim().substring(0, OnboardingConstants.MAX_WORKFLOW_VARIABLE_TEXT) : text.trim());
            } else if (value instanceof Number || value instanceof Boolean) {
                variables.put("answer_" + key, value);
            }
        }
        return variables;
    }
}
