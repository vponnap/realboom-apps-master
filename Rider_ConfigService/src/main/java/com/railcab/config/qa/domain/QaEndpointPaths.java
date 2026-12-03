package com.railcab.config.qa.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Turns the path of a call into the form the inventory compares: no query, no fragment, no empty or trailing slash
 * segments, and every segment that looks like an id replaced by {@code {id}}. Pure and stateless.
 */
public final class QaEndpointPaths {

    public static final String ID = "{id}";

    private static final Pattern DIGITS = Pattern.compile("^\\d+$");
    private static final Pattern UUID = Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final Pattern LONG_HEX = Pattern.compile("^[0-9a-fA-F]{16,}$");
    private static final Pattern ULID = Pattern.compile("^[0-9A-HJKMNP-TV-Za-hjkmnp-tv-z]{26}$");
    private static final Pattern OPAQUE_TOKEN = Pattern.compile("^[A-Za-z0-9_-]{22,}$");

    private QaEndpointPaths() {
    }

    /**
     * The comparable form of a path.
     *
     * @param path the path of a call, with or without a query
     * @return for example {@code /api/v1/uam/users/{id}}; {@code /} for an empty path
     */
    public static String normalize(String path) {
        if (path == null) {
            return "/";
        }
        String clean = path.strip();
        int cut = firstOf(clean, '?', '#');
        if (cut >= 0) {
            clean = clean.substring(0, cut);
        }
        List<String> kept = new ArrayList<>();
        for (String segment : clean.split("/")) {
            if (!segment.isBlank()) {
                kept.add(isId(segment) ? ID : segment);
            }
        }
        return "/" + String.join("/", kept);
    }

    /** The segments of an already normalised path or of a catalog pattern. */
    public static List<String> segments(String path) {
        List<String> out = new ArrayList<>();
        for (String segment : path.split("/")) {
            if (!segment.isBlank()) {
                out.add(segment);
            }
        }
        return out;
    }

    /** Whether a path segment is an identifier rather than a fixed part of the address. */
    public static boolean isId(String segment) {
        if (segment.startsWith("{") && segment.endsWith("}")) {
            return true;
        }
        return DIGITS.matcher(segment).matches() || UUID.matcher(segment).matches() || LONG_HEX.matcher(segment).matches()
                || ULID.matcher(segment).matches() || (OPAQUE_TOKEN.matcher(segment).matches() && hasLetterAndDigit(segment));
    }

    private static boolean hasLetterAndDigit(String text) {
        boolean letter = false;
        boolean digit = false;
        for (char c : text.toCharArray()) {
            letter |= Character.isLetter(c);
            digit |= Character.isDigit(c);
        }
        return letter && digit;
    }

    private static int firstOf(String text, char a, char b) {
        int i = text.indexOf(a);
        int j = text.indexOf(b);
        return i < 0 ? j : j < 0 ? i : Math.min(i, j);
    }
}
