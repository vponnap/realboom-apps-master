package com.railcab.franchise.domain;

import java.util.Arrays;
import java.util.Locale;

/** Reads the name of an enum constant from text, with an error written for the person who typed it. */
public final class EnumParser {

    private EnumParser() {
    }

    /**
     * @param value text such as {@code percentage}; case and surrounding spaces are ignored
     * @param what  the field's name for the error message
     * @return the constant, or null when {@code value} is null or blank
     * @throws FranchiseException (INVALID) when the text names no constant
     */
    public static <T extends Enum<T>> T parseOrNull(Class<T> type, String value, String what) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw FranchiseException.invalid(what + " must be one of " + Arrays.toString(type.getEnumConstants()));
        }
    }

    /** As {@link #parseOrNull}, but a missing value is an error too. */
    public static <T extends Enum<T>> T parse(Class<T> type, String value, String what) {
        T parsed = parseOrNull(type, value, what);
        if (parsed == null) {
            throw FranchiseException.invalid(what + " is required");
        }
        return parsed;
    }
}
