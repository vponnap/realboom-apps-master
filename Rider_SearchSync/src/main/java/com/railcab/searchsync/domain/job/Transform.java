package com.railcab.searchsync.domain.job;

/** The value transforms a field mapping can apply. See {@code TransformEngine} for the exact semantics. */
public enum Transform {
    COPY,
    TO_STRING,
    LOWERCASE,
    UPPERCASE,
    TRIM,
    CONCAT,
    PHONE_DIGITS,
    FULL_NAME,
    JOIN,
    FIRST,
    TO_INSTANT,
    START_OF_DAY_UTC,
    MASK,
    CONSTANT,
    LOOKUP,
    CUSTOM;

    /** Transforms whose result is an ISO-8601 instant string, the only form date slots accept. */
    public boolean producesInstant() {
        return this == TO_INSTANT || this == START_OF_DAY_UTC;
    }
}
