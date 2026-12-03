package com.rider.onboardingservice.service;

import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.exception.OnboardingException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import static com.rider.onboardingservice.service.SchemaValidationConstants.DOCUMENT_TYPE_INVALID;
import static com.rider.onboardingservice.service.SchemaValidationConstants.DOCUMENT_TYPE_REGEX;
import static com.rider.onboardingservice.service.SchemaValidationConstants.FIELD_KEY_BLANK;
import static com.rider.onboardingservice.service.SchemaValidationConstants.FIELD_KEY_DUPLICATE;
import static com.rider.onboardingservice.service.SchemaValidationConstants.LENGTH_NEGATIVE;
import static com.rider.onboardingservice.service.SchemaValidationConstants.LENGTH_RANGE;
import static com.rider.onboardingservice.service.SchemaValidationConstants.MAX_PATTERN_LENGTH;
import static com.rider.onboardingservice.service.SchemaValidationConstants.MAX_REPORTED_PROBLEMS;
import static com.rider.onboardingservice.service.SchemaValidationConstants.MESSAGE_PREFIX;
import static com.rider.onboardingservice.service.SchemaValidationConstants.PATTERN_INVALID;
import static com.rider.onboardingservice.service.SchemaValidationConstants.PATTERN_TOO_LONG;
import static com.rider.onboardingservice.service.SchemaValidationConstants.PROBLEM_SEPARATOR;
import static com.rider.onboardingservice.service.SchemaValidationConstants.STEPS_MISSING;
import static com.rider.onboardingservice.service.SchemaValidationConstants.STEP_KEY_BLANK;
import static com.rider.onboardingservice.service.SchemaValidationConstants.STEP_KEY_DUPLICATE;
import static com.rider.onboardingservice.service.SchemaValidationConstants.VALUE_NOT_FINITE;
import static com.rider.onboardingservice.service.SchemaValidationConstants.VALUE_RANGE;

/**
 * Checks an admin-authored onboarding form before it is saved as a draft or published, so a form that would break
 * the app (a pattern that does not compile, a minimum above its maximum) never reaches an applicant.
 *
 * <p>Pure and stateless. Problems are collected and reported together, each naming its step or field.
 */
public final class OnboardingSchemaValidator {

    private static final Pattern DOCUMENT_TYPE = Pattern.compile(DOCUMENT_TYPE_REGEX);

    private OnboardingSchemaValidator() {
    }

    /**
     * Throws when the definition has a problem; returns quietly when it is fine.
     *
     * @throws OnboardingException (HTTP 400) listing what to fix
     */
    public static void validate(OnboardingSchemaDefinition definition) {
        List<String> problems = problemsOf(definition);
        if (problems.isEmpty()) {
            return;
        }
        List<String> shown = problems.size() > MAX_REPORTED_PROBLEMS ? problems.subList(0, MAX_REPORTED_PROBLEMS) : problems;
        String more = problems.size() > shown.size() ? " (and " + (problems.size() - shown.size()) + " more)" : "";
        throw new OnboardingException(MESSAGE_PREFIX + String.join(PROBLEM_SEPARATOR, shown) + more);
    }

    /** Every problem of the definition, in form order; empty when it is fine. */
    static List<String> problemsOf(OnboardingSchemaDefinition definition) {
        List<String> problems = new ArrayList<>();
        if (definition == null || definition.getSteps() == null) {
            problems.add(STEPS_MISSING);
            return problems;
        }
        Set<String> stepKeys = new HashSet<>();
        Set<String> fieldKeys = new HashSet<>();
        int position = 0;
        for (SchemaStep step : definition.getSteps()) {
            position++;
            String stepKey = step == null ? null : step.getKey();
            if (isBlank(stepKey)) {
                problems.add(String.format(STEP_KEY_BLANK, position));
            } else if (!stepKeys.add(stepKey.trim())) {
                problems.add(String.format(STEP_KEY_DUPLICATE, stepKey.trim()));
            }
            if (step == null || step.getFields() == null) {
                continue;
            }
            String stepName = isBlank(stepKey) ? "#" + position : stepKey.trim();
            for (SchemaField field : step.getFields()) {
                checkField(field, stepName, fieldKeys, problems);
            }
        }
        return problems;
    }

    private static void checkField(SchemaField field, String stepName, Set<String> fieldKeys, List<String> problems) {
        if (field == null) {
            return;
        }
        if (isBlank(field.getKey())) {
            problems.add(String.format(FIELD_KEY_BLANK, stepName));
            return;
        }
        String key = field.getKey().trim();
        if (!fieldKeys.add(key)) {
            problems.add(String.format(FIELD_KEY_DUPLICATE, key, stepName));
        }
        checkPattern(field, key, problems);
        checkLengths(field, key, problems);
        checkValues(field, key, problems);
        checkDocumentType(field, key, problems);
    }

    /** Optional: a form authored before document types existed has none. Blank counts as none. */
    private static void checkDocumentType(SchemaField field, String key, List<String> problems) {
        String documentType = field.getDocumentType();
        if (isBlank(documentType)) {
            return;
        }
        if (!DOCUMENT_TYPE.matcher(documentType).matches()) {
            problems.add(String.format(DOCUMENT_TYPE_INVALID, key));
        }
    }

    private static void checkPattern(SchemaField field, String key, List<String> problems) {
        String pattern = field.getPattern();
        if (pattern == null || pattern.isEmpty()) {
            return;
        }
        if (pattern.length() > MAX_PATTERN_LENGTH) {
            problems.add(String.format(PATTERN_TOO_LONG, key, MAX_PATTERN_LENGTH));
            return;
        }
        try {
            Pattern.compile(pattern);
        } catch (PatternSyntaxException e) {
            problems.add(String.format(PATTERN_INVALID, key, e.getDescription()));
        }
    }

    private static void checkLengths(SchemaField field, String key, List<String> problems) {
        Integer min = field.getMinLength();
        Integer max = field.getMaxLength();
        if ((min != null && min < 0) || (max != null && max < 0)) {
            problems.add(String.format(LENGTH_NEGATIVE, key));
        } else if (min != null && max != null && min > max) {
            problems.add(String.format(LENGTH_RANGE, key, min, max));
        }
    }

    private static void checkValues(SchemaField field, String key, List<String> problems) {
        Double min = field.getMinValue();
        Double max = field.getMaxValue();
        if ((min != null && !Double.isFinite(min)) || (max != null && !Double.isFinite(max))) {
            problems.add(String.format(VALUE_NOT_FINITE, key));
        } else if (min != null && max != null && min > max) {
            problems.add(String.format(VALUE_RANGE, key, trimmed(min), trimmed(max)));
        }
    }

    /** A number without a trailing ".0" for whole values, for readable messages. */
    private static String trimmed(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
