package com.railcab.franchise.domain;

/** Reads optional text the way every input is read here: blank means not given. */
public final class BlankText {

    private BlankText() {
    }

    /** The trimmed text, or null when it is null or blank. */
    public static String toNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
