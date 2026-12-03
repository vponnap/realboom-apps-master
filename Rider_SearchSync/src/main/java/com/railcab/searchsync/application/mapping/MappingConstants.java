package com.railcab.searchsync.application.mapping;

/** Fixed defaults of the field transforms (see {@link TransformEngine}). */
final class MappingConstants {

    /** Zone used when a mapping names none. */
    static final String DEFAULT_ZONE = "UTC";
    /** Separator of the JOIN transform when a mapping names none. */
    static final String DEFAULT_JOIN_SEPARATOR = ",";
    /** Character that replaces hidden characters in the MASK transform. */
    static final char MASK_CHARACTER = '*';
    /** Everything that is not a digit; removed from phone numbers. */
    static final String NON_DIGITS_REGEX = "[^0-9]";

    private MappingConstants() {
    }
}
