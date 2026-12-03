package com.rider.dispatchservice.dispatch.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.shared.VehicleTypeCodes;

import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the driver-search radius steps of the {@code dispatch.searchRadiiKm} and
 * {@code dispatch.searchRadiiKmByVehicleType} settings, and caps them. A step list is valid when it is a JSON array of
 * 1 to 6 strictly ascending numbers between 0.5 and 50 km (the rule Config applies when the value is set); anything
 * else is reported as invalid, never thrown, so a bad value can never stop a dispatch round. Pure functions.
 */
public final class SearchRadiusSteps {

    /** Local JSON reader; only used to read setting values, never to write. */
    private static final ObjectMapper JSON = new ObjectMapper();

    private SearchRadiusSteps() {
    }

    /**
     * The entry of the by-vehicle-type object for one vehicle type.
     *
     * @param valid false when the object (or the entry for this vehicle type) is not valid
     * @param steps the steps for the vehicle type; null when the type is not listed (or the value is not valid)
     */
    public record VehicleEntry(boolean valid, double[] steps) {

        static VehicleEntry invalid() {
            return new VehicleEntry(false, null);
        }

        static VehicleEntry notListed() {
            return new VehicleEntry(true, null);
        }
    }

    /**
     * Parses a step list.
     *
     * @param json the setting value, e.g. {@code [2, 4, 6]}
     * @return the steps, or empty when the value is missing or breaks the rules
     */
    public static Optional<double[]> parse(String json) {
        return readTree(json).flatMap(SearchRadiusSteps::steps);
    }

    /**
     * Looks a vehicle type up in the by-vehicle-type object ({@code {"BIKE": [2, 4, 6]}}). Keys match the vehicle
     * type's code or display name, ignoring case, for any type of the Config catalogue; keys not shaped like a
     * vehicle-type code are ignored.
     *
     * @param json        the setting value
     * @param vehicleType the ride's vehicle type; null means "not listed"
     */
    public static VehicleEntry forVehicleType(String json, String vehicleType) {
        Optional<JsonNode> tree = readTree(json);
        if (tree.isEmpty() || !tree.get().isObject()) {
            return VehicleEntry.invalid();
        }
        if (vehicleType == null) {
            return VehicleEntry.notListed();
        }
        Iterator<Map.Entry<String, JsonNode>> fields = tree.get().fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (vehicleType.equals(VehicleTypeCodes.normalizeOrNull(field.getKey()))) {
                return steps(field.getValue()).map(s -> new VehicleEntry(true, s)).orElseGet(VehicleEntry::invalid);
            }
        }
        return VehicleEntry.notListed();
    }

    /**
     * Caps every step at {@code capKm}; steps that become equal after capping are kept once, so the search never
     * repeats the same radius.
     *
     * @param steps ascending steps
     * @param capKm the largest radius allowed
     * @return the capped steps, ascending, never empty when {@code steps} is not empty
     */
    public static double[] capped(double[] steps, double capKm) {
        return Arrays.stream(steps).map(step -> Math.min(step, capKm)).distinct().toArray();
    }

    private static Optional<JsonNode> readTree(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(JSON.readTree(json));
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
    }

    private static Optional<double[]> steps(JsonNode node) {
        if (node == null || !node.isArray() || node.size() < DispatchConstants.RADIUS_STEPS_MIN_COUNT
                || node.size() > DispatchConstants.RADIUS_STEPS_MAX_COUNT) {
            return Optional.empty();
        }
        double[] steps = new double[node.size()];
        for (int i = 0; i < node.size(); i++) {
            JsonNode value = node.get(i);
            if (!value.isNumber()) {
                return Optional.empty();
            }
            double km = value.asDouble();
            boolean inRange = km >= DispatchConstants.RADIUS_STEP_MIN_KM && km <= DispatchConstants.RADIUS_STEP_MAX_KM;
            if (!inRange || (i > 0 && km <= steps[i - 1])) {
                return Optional.empty();
            }
            steps[i] = km;
        }
        return Optional.of(steps);
    }

}
