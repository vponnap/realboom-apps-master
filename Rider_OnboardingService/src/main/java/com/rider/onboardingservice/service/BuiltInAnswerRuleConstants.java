package com.rider.onboardingservice.service;

import java.util.Set;

/**
 * Fixed values of the answer rules that apply whatever the published form says (see {@link BuiltInAnswerRules}), so a
 * form published before a rule existed still enforces it.
 */
public final class BuiltInAnswerRuleConstants {

    /**
     * A person's name: letters of any script (Indian scripts included) and their combining marks, spaces, '.',
     * apostrophes (' and ’) and hyphens, starting with a letter. Same rule as Rider_UAM self-registration and the apps.
     */
    public static final String PERSON_NAME_REGEX = "^[\\p{L}\\p{M}][\\p{L}\\p{M} .'’-]*$";

    /** Shortest person name, after trimming. */
    public static final int PERSON_NAME_MIN_LENGTH = 2;

    /** Longest person name, after trimming. */
    public static final int PERSON_NAME_MAX_LENGTH = 80;

    /** Longest account holder name on the default driver form (bank account names run longer than a person's name). */
    public static final int ACCOUNT_HOLDER_NAME_MAX_LENGTH = 100;

    /** Message shown under a name field of the default forms. */
    public static final String PERSON_NAME_FIELD_MESSAGE =
            "Name may contain only letters, spaces, '.', apostrophe and hyphen.";

    /** Problem reported (after the field label) for a name answer outside the rule. */
    public static final String PERSON_NAME_PROBLEM = "may contain only letters, spaces, '.', apostrophe and hyphen.";

    /** TEXT field keys that hold a person's name and get the name rule when the form sets no pattern of its own. */
    public static final Set<String> PERSON_NAME_KEYS = Set.of("fullName", "accountHolderName");

    /** Answer key of the date of birth. */
    public static final String DATE_OF_BIRTH_KEY = "dateOfBirth";

    /** Label used when the form has no label for {@link #DATE_OF_BIRTH_KEY}. */
    public static final String DATE_OF_BIRTH_LABEL = "Date of Birth";

    /** Minimum driver age when {@code onboarding.driver.min-age-years} is not set. */
    public static final int DEFAULT_DRIVER_MIN_AGE_YEARS = 18;

    /** Problem reported for a date of birth that is not an ISO date (yyyy-MM-dd). */
    public static final String DATE_OF_BIRTH_INVALID = "must be a valid date (YYYY-MM-DD).";

    /** Problem reported for a date of birth after today. */
    public static final String DATE_OF_BIRTH_IN_FUTURE = "cannot be in the future.";

    /** Problem reported for a driver younger than the minimum age; %d is that age. */
    public static final String DRIVER_TOO_YOUNG = "you must be at least %d years old to register as a driver.";

    /** Separator between a field label and its problem. */
    public static final String LABEL_SEPARATOR = ": ";

    private BuiltInAnswerRuleConstants() {
    }
}
