package com.railcab.config.definition.model;

/** Data type of a setting; decides how a raw value is validated and normalised. */
public enum ValueType {
    /** Free text; min/max (when given) bound the length. */
    STRING,
    /** Whole number (64 bit). */
    INT,
    /** Decimal number. */
    DECIMAL,
    /** true or false. */
    BOOLEAN,
    /** Whole number of seconds, never negative. */
    DURATION_SECONDS,
    /** One of the definition enum values. */
    ENUM,
    /** Any valid JSON document. */
    JSON
}
