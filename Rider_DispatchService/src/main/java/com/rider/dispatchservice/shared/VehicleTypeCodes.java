package com.rider.dispatchservice.shared;

import com.rider.dispatchservice.shared.constants.VehicleTypeConstants;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Vehicle-type codes as Dispatch stores, matches and sends them. The catalogue of types is owned by
 * Rider_ConfigService (Config settings, Vehicle types), so a type onboarded there can be dispatched without a code
 * change here. This helper only turns a typed or legacy value into the one stored form.
 */
public final class VehicleTypeCodes {

    public static final String BIKE = "BIKE";
    public static final String AUTO = "AUTO";
    public static final String CAB_ECONOMY = "CAB_ECONOMY";
    public static final String CAB_PREMIUM = "CAB_PREMIUM";
    public static final String BATTERY_CAB = "BATTERY_CAB";

    private static final Pattern CODE = Pattern.compile(VehicleTypeConstants.CODE_REGEX);
    private static final Pattern SEPARATORS = Pattern.compile("[-\\s]+");

    private VehicleTypeCodes() {
    }

    /**
     * The stored code for a value: trimmed, separators turned to underscores and upper-cased, so the display names
     * ("Cab Economy", "cab-economy") still map to {@code CAB_ECONOMY}.
     *
     * @return the code, or {@code null} for a null or blank value
     * @throws IllegalArgumentException when the value is not shaped like a vehicle-type code
     */
    public static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String code = SEPARATORS.matcher(value.trim()).replaceAll(VehicleTypeConstants.WORD_SEPARATOR)
                .toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Unknown vehicle type: " + value);
        }
        return code;
    }

    /** {@link #normalize} for a lookup key: null instead of an exception when the value is not a code. */
    public static String normalizeOrNull(String value) {
        try {
            return normalize(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * The words shown for a code on the wire: {@code CAB_ECONOMY} is "Cab Economy" (the name the five original types
     * always had), {@code SUV_XL} is "Suv Xl". {@link #normalize} accepts it back.
     */
    public static String displayName(String code) {
        if (code == null || code.isBlank()) {
            return code;
        }
        return Arrays.stream(code.split(VehicleTypeConstants.WORD_SEPARATOR))
                .filter(word -> !word.isEmpty())
                .map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }
}
