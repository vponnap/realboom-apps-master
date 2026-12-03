package com.rider.onboardingservice.service;

/** Fixed limits and message templates of {@link OnboardingSchemaValidator}. */
public final class SchemaValidationConstants {

    /** Longest custom pattern an admin may enter. A cap keeps a pasted catastrophic pattern from reaching the submit path. */
    public static final int MAX_PATTERN_LENGTH = 500;

    /** Most problems named in one message, so a badly broken form still gets a readable answer. */
    public static final int MAX_REPORTED_PROBLEMS = 10;

    /** Separator between the problems of one message. */
    public static final String PROBLEM_SEPARATOR = "; ";

    /** Opening of every message: says the version cannot be saved or published as it stands. */
    public static final String MESSAGE_PREFIX = "The form has problems: ";

    public static final String STEPS_MISSING = "the form has no steps list";
    public static final String STEP_KEY_BLANK = "step %d has no key";
    public static final String STEP_KEY_DUPLICATE = "step key '%s' is used more than once";
    public static final String FIELD_KEY_BLANK = "a field in step '%s' has no key";
    public static final String FIELD_KEY_DUPLICATE = "field key '%s' is used more than once (step '%s')";
    public static final String PATTERN_TOO_LONG = "field '%s': the pattern is longer than %d characters";
    public static final String PATTERN_INVALID = "field '%s': the pattern is not a valid regular expression (%s)";
    public static final String LENGTH_NEGATIVE = "field '%s': minimum and maximum length cannot be negative";
    public static final String LENGTH_RANGE = "field '%s': minimum length (%d) is greater than maximum length (%d)";
    public static final String VALUE_NOT_FINITE = "field '%s': minimum and maximum value must be real numbers";
    /** A DMS document type code: upper-case letters, digits and underscores, starting with a letter, 3 to 60 characters. */
    public static final String DOCUMENT_TYPE_REGEX = "^[A-Z][A-Z0-9_]{2,59}$";
    public static final String DOCUMENT_TYPE_INVALID =
            "field '%s': the document type must be 3 to 60 upper-case letters, digits or underscores, starting with a letter";
    public static final String VALUE_RANGE ="field '%s': minimum value (%s) is greater than maximum value (%s)";

    private SchemaValidationConstants() {
    }
}
