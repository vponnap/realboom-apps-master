package com.railcab.franchise.application;

/** Tidies the free text of a driver membership (name, phone, email) before it is stored. Pure; no business rules. */
final class DriverText {

    private DriverText() {
    }

    /** True for null, empty or whitespace-only text. */
    static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    /** The text trimmed and cut to {@code max} characters; null when it is blank. */
    static String capped(String text, int max) {
        if (blank(text)) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
