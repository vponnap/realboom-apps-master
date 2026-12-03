package com.rider.pricingservice.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

/**
 * Vehicle-type codes as Pricing stores and looks them up. The catalogue of types is owned by Rider_ConfigService
 * (Config settings, Vehicle types), so a type onboarded there can carry a rate card line, a geo-zone filter and a fare
 * estimate without a code change here. This helper only turns a typed or legacy value into the one stored form.
 */
public final class VehicleTypeCodes {

    public static final String BIKE = "BIKE";
    public static final String AUTO = "AUTO";
    public static final String CAB_ECONOMY = "CAB_ECONOMY";
    public static final String CAB_PREMIUM = "CAB_PREMIUM";
    public static final String BATTERY_CAB = "BATTERY_CAB";

    /** Same shape Config accepts for a vehicle-type code ({@code VehicleTypeConstants.CODE_PATTERN}). */
    private static final Pattern CODE = Pattern.compile(PricingConstants.VEHICLE_TYPE_CODE_REGEX);
    private static final Pattern SEPARATORS = Pattern.compile("[-\\s]+");

    private VehicleTypeCodes() {
    }

    /**
     * The stored code for a value: trimmed, separators turned to underscores and upper-cased, so the legacy display
     * names ("Cab Economy", "cab-economy") still map to {@code CAB_ECONOMY}.
     *
     * @return the code, or {@code null} for a null or blank value
     * @throws IllegalArgumentException when the value is not shaped like a vehicle-type code
     */
    public static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String code = SEPARATORS.matcher(value.trim()).replaceAll("_").toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Unknown vehicle type: " + value);
        }
        return code;
    }

    /**
     * The words shown for a code in a fare estimate: {@code CAB_ECONOMY} is "Cab Economy", {@code SUV_XL} is "Suv Xl".
     * The five original types keep the names they always had; the Config catalogue holds the proper display name.
     */
    public static String displayName(String code) {
        if (code == null || code.isBlank()) {
            return code;
        }
        return Arrays.stream(code.split("_"))
                .filter(word -> !word.isEmpty())
                .map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }
}
