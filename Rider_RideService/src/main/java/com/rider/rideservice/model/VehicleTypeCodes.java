package com.rider.rideservice.model;

import com.rider.rideservice.shared.exception.BookingException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Vehicle-type codes as Ride stores and sends them. The catalogue of types is owned by Rider_ConfigService, so a type
 * onboarded there can be booked without a code change here; this helper only turns a typed or legacy value into the one
 * stored form. Values already stored (the enum names, e.g. {@code CAB_ECONOMY}) are unchanged.
 */
public final class VehicleTypeCodes {

    private static final Pattern CODE = Pattern.compile(VehicleTypeConstants.CODE_REGEX);
    private static final Pattern SEPARATORS = Pattern.compile("[-\s]+");

    private VehicleTypeCodes() {
    }

    /**
     * The stored code for a request value: trimmed, separators turned to underscores, upper-cased, so the display names
     * ("Cab Economy") still map to {@code CAB_ECONOMY}. A null or blank value is the default type, as a booking without a
     * type always was.
     *
     * @throws BookingException (HTTP 400 through the standard error envelope) when the value is not shaped like a vehicle-type code
     */
    public static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return VehicleTypeConstants.DEFAULT_CODE;
        }
        String code = SEPARATORS.matcher(value.trim()).replaceAll("_").toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new BookingException("Unknown vehicle type: " + value);
        }
        return code;
    }
}
