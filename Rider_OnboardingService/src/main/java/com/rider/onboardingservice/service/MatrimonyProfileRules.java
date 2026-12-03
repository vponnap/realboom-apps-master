package com.rider.onboardingservice.service;

import static com.rider.onboardingservice.service.MatrimonyProfileRuleConstants.*;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * The rules the matrimony API applies to a new profile, checked on the sign-up answers before any account exists. Pure: no I/O.
 *
 * <p>Only answers that are present are judged here; whether a field is required is the form's own rule. A problem is
 * reported as {@code "<field label>: <message>"}, the same shape as the form's other errors.
 */
final class MatrimonyProfileRules {

    private MatrimonyProfileRules() {
    }

    /**
     * @param answers         the submitted answers
     * @param label           the display label of a field key (falls back to the key when it returns null)
     * @param today           the current date
     * @param minimumAgeYears youngest accepted age in years; 0 or less turns the age check off
     * @return the problems found, empty when the profile would be accepted
     */
    static List<String> validate(Map<String, Object> answers, UnaryOperator<String> label, LocalDate today, int minimumAgeYears) {
        List<String> errors = new ArrayList<>();
        String gender = text(answers.get(KEY_GENDER));
        if (gender != null && !GENDERS.contains(gender)) {
            errors.add(named(label, KEY_GENDER) + ": " + MSG_GENDER);
        }
        String marital = text(answers.get(KEY_MARITAL_STATUS));
        if (marital != null && !MARITAL_STATUSES.contains(marital)) {
            errors.add(named(label, KEY_MARITAL_STATUS) + ": " + MSG_MARITAL_STATUS);
        }
        String birth = text(answers.get(KEY_DATE_OF_BIRTH));
        if (birth != null) {
            checkBirthDate(errors, named(label, KEY_DATE_OF_BIRTH), birth, today, minimumAgeYears);
        }
        String height = text(answers.get(KEY_HEIGHT_CM));
        if (height != null && !heightInRange(height)) {
            errors.add(named(label, KEY_HEIGHT_CM) + ": " + MSG_HEIGHT);
        }
        return errors;
    }

    private static void checkBirthDate(List<String> errors, String name, String value, LocalDate today, int minimumAgeYears) {
        LocalDate born;
        try {
            born = LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            errors.add(name + ": " + MSG_DATE_INVALID);
            return;
        }
        if (!born.isBefore(today)) {
            errors.add(name + ": " + MSG_DATE_NOT_PAST);
        } else if (minimumAgeYears > 0 && born.isAfter(today.minusYears(minimumAgeYears))) {
            errors.add(name + ": " + String.format(MSG_TOO_YOUNG, minimumAgeYears));
        }
    }

    private static boolean heightInRange(String value) {
        try {
            long height = new java.math.BigDecimal(value).longValueExact();
            return height >= MIN_HEIGHT_CM && height <= MAX_HEIGHT_CM;
        } catch (ArithmeticException | NumberFormatException e) {
            return false;
        }
    }

    private static String named(UnaryOperator<String> label, String key) {
        String name = label.apply(key);
        return name == null || name.isBlank() ? key : name;
    }

    private static String text(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }
}
