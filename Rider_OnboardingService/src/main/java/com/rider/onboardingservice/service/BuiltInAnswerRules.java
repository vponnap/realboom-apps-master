package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Answer rules enforced at submit time whatever the published form says: forms already published in a database do not
 * get later changes to the default definitions, so these keep every form safe.
 * <ul>
 *   <li>A person-name TEXT field ({@link BuiltInAnswerRuleConstants#PERSON_NAME_KEYS}) with no pattern of its own
 *       must follow the person-name rule.</li>
 *   <li>A DRIVER's date of birth must be an ISO date, not in the future, and at least the minimum age before today
 *       ({@code onboarding.driver.min-age-years}, default 18).</li>
 * </ul>
 */
@Component
public class BuiltInAnswerRules {

    private static final Pattern PERSON_NAME = Pattern.compile(BuiltInAnswerRuleConstants.PERSON_NAME_REGEX);

    private final Clock clock;
    private final int driverMinAgeYears;

    public BuiltInAnswerRules(Clock clock,
                              @Value("${onboarding.driver.min-age-years:" + BuiltInAnswerRuleConstants.DEFAULT_DRIVER_MIN_AGE_YEARS + "}")
                              int driverMinAgeYears) {
        this.clock = clock;
        this.driverMinAgeYears = driverMinAgeYears;
    }

    /** The defaults (UTC system clock, minimum driver age 18), for code built without Spring. */
    public static BuiltInAnswerRules withDefaults() {
        return new BuiltInAnswerRules(Clock.systemUTC(), BuiltInAnswerRuleConstants.DEFAULT_DRIVER_MIN_AGE_YEARS);
    }

    /** True when {@code key} names a person-name field that gets the built-in name rule. */
    public boolean isPersonNameKey(String key) {
        return key != null && BuiltInAnswerRuleConstants.PERSON_NAME_KEYS.contains(key);
    }

    /** True when {@code value}, trimmed, has only the characters of a person's name and starts with a letter. */
    public boolean isValidPersonName(String value) {
        return value != null && PERSON_NAME.matcher(value.strip()).matches();
    }

    /**
     * The date-of-birth problem of a submission, if any: only for a DRIVER and only when a date of birth was given
     * (whether it is required is the form's business).
     *
     * @param labels field key to its label on the form (may answer null)
     * @return the problem, prefixed with the field label, or empty when there is none
     */
    public Optional<String> dateOfBirthProblem(String typeCode, Map<String, Object> answers, UnaryOperator<String> labels) {
        if (!OnboardingDomainConstants.TYPE_DRIVER.equals(typeCode) || answers == null) {
            return Optional.empty();
        }
        Object raw = answers.get(BuiltInAnswerRuleConstants.DATE_OF_BIRTH_KEY);
        if (raw == null || raw.toString().isBlank()) {
            return Optional.empty();
        }
        String label = Optional.ofNullable(labels.apply(BuiltInAnswerRuleConstants.DATE_OF_BIRTH_KEY))
                .orElse(BuiltInAnswerRuleConstants.DATE_OF_BIRTH_LABEL);
        return driverDateOfBirthProblem(raw.toString().strip())
                .map(problem -> label + BuiltInAnswerRuleConstants.LABEL_SEPARATOR + problem);
    }

    private Optional<String> driverDateOfBirthProblem(String value) {
        LocalDate born;
        try {
            born = LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return Optional.of(BuiltInAnswerRuleConstants.DATE_OF_BIRTH_INVALID);
        }
        LocalDate today = LocalDate.now(clock);
        if (born.isAfter(today)) {
            return Optional.of(BuiltInAnswerRuleConstants.DATE_OF_BIRTH_IN_FUTURE);
        }
        if (born.isAfter(today.minusYears(driverMinAgeYears))) {
            return Optional.of(BuiltInAnswerRuleConstants.DRIVER_TOO_YOUNG.formatted(driverMinAgeYears));
        }
        return Optional.empty();
    }
}
