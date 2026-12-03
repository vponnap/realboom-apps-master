package com.railcab.config.setting;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.config.common.ConfigException;

/**
 * Content rules of the radius JSON settings, applied when a value is set (and to the catalog default):
 * <ul>
 * <li>{@code dispatch.searchRadiiKm}: an array of 1 to 6 numbers, each 0.5 to 50 km, strictly ascending;</li>
 * <li>{@code dispatch.searchRadiiKmByVehicleType}: an object whose keys are vehicle type codes (upper case, e.g.
 * {@code BIKE}) and whose values are such arrays; {@code {}} means "no per-type steps".</li>
 * </ul>
 * A wrong value would stop dispatch in a city, so it is refused here rather than ignored later. Other keys pass.
 */
@Component
public class SearchRadiusValueValidator {

    /**
     * Checks the parsed value of a radius setting; does nothing for other keys.
     *
     * @throws ConfigException 400 naming what is expected (never the value)
     */
    public void validate(String key, JsonNode value) {
        if (SearchRadiusConstants.SEARCH_RADII_KEY.equals(key)) {
            steps(key, value);
        } else if (SearchRadiusConstants.SEARCH_RADII_BY_VEHICLE_TYPE_KEY.equals(key)) {
            byVehicleType(key, value);
        }
    }

    private static void byVehicleType(String key, JsonNode value) {
        if (!value.isObject()) {
            throw new ConfigException("Setting " + key + " must be a JSON object of vehicle type to radius steps, "
                    + "e.g. {\"BIKE\":[2,4,6]}");
        }
        for (Map.Entry<String, JsonNode> e : value.properties()) {
            if (!SearchRadiusConstants.VEHICLE_TYPE.matcher(e.getKey()).matches()) {
                throw new ConfigException("Setting " + key + " keys must be vehicle type codes in upper case, e.g. BIKE");
            }
            steps(key + " (" + e.getKey() + ")", e.getValue());
        }
    }

    private static void steps(String what, JsonNode value) {
        if (!value.isArray() || value.size() < SearchRadiusConstants.MIN_STEPS
                || value.size() > SearchRadiusConstants.MAX_STEPS) {
            throw new ConfigException("Setting " + what + " must be an array of 1 to 6 radius steps in km, e.g. [2,4,6]");
        }
        BigDecimal previous = null;
        for (JsonNode step : value) {
            if (!step.isNumber()) {
                throw new ConfigException("Setting " + what + " radius steps must be numbers in km");
            }
            BigDecimal km = step.decimalValue();
            if (km.compareTo(SearchRadiusConstants.MIN_STEP_KM) < 0 || km.compareTo(SearchRadiusConstants.MAX_STEP_KM) > 0) {
                throw new ConfigException("Setting " + what + " radius steps must each be between 0.5 and 50 km");
            }
            if (previous != null && km.compareTo(previous) <= 0) {
                throw new ConfigException("Setting " + what + " radius steps must be in ascending order");
            }
            previous = km;
        }
    }
}
