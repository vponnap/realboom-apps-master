package com.railcab.config.city;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Reads and writes the stored boundary text ({@code [[lat,lng],...]}, the format of Rider_PricingService
 * {@code geo_zones.polygon_coordinates}). Coordinates stay {@link BigDecimal} so what the admin drew is what is
 * stored and served back.
 */
public final class CityBoundaryJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<List<BigDecimal>>> POINTS = new TypeReference<>() { };

    private CityBoundaryJson() {
    }

    /** JSON text of the points, or null for none. */
    public static String write(List<List<BigDecimal>> points) {
        if (points == null || points.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(points);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("boundary cannot be written as JSON", e);
        }
    }

    /** The stored points; empty when none or when the text is not a valid point list. */
    public static List<List<BigDecimal>> read(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<List<BigDecimal>> points = MAPPER.readValue(json, POINTS);
            return points == null ? List.of() : points;
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }
}
