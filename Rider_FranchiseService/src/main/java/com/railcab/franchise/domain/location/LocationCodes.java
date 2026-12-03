package com.railcab.franchise.domain.location;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Codes for places made from the free text of the first-release plans (a state code, a district code or a typed city). The same
 * rules are applied by the V4 migration in SQL, so a place created by the migration and one found later by the old API agree.
 */
public final class LocationCodes {

    private LocationCodes() {
    }

    /** A state's code: trimmed and upper-cased. */
    public static String state(String stateCode) {
        return clean(stateCode);
    }

    /** A district's code: the district code, behind the state code when there is one (district codes repeat between states). */
    public static String district(String stateCode, String districtCode) {
        String district = clean(districtCode);
        String state = clean(stateCode);
        return cut(state.isEmpty() ? district : state + "-" + district);
    }

    /** A typed city's code: its name in capitals with other characters collapsed to "-", then the state code when there is one. */
    public static String city(String name, String stateCode) {
        String trimmed = name == null ? "" : name.trim();
        String slug = trimmed.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            slug = "X" + md5(trimmed.toLowerCase(Locale.ROOT)).substring(0, 11);
        }
        String state = clean(stateCode);
        return cut(state.isEmpty() ? slug : slug + "-" + state);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String cut(String value) {
        return value.length() > LocationConstants.MAX_CODE_LENGTH ? value.substring(0, LocationConstants.MAX_CODE_LENGTH) : value;
    }

    private static String md5(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 is not available", e);
        }
    }
}
