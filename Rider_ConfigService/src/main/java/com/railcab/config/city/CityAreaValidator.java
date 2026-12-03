package com.railcab.config.city;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.railcab.config.city.model.CityServiceStatus;
import com.railcab.config.city.model.CityTier;
import com.railcab.config.common.ConfigException;

/**
 * Checks and normalises the service-area fields of a city request (section 7.1): coordinate ranges, centre given
 * as a pair, radius range, boundary size and points, tier and status names. Every failure is a 400
 * {@link ConfigException} in the standard envelope; messages say what is expected and never echo the value.
 */
public final class CityAreaValidator {

    private CityAreaValidator() {
    }

    /** Fails unless both or neither of the centre coordinates are given; checks their ranges. */
    public static void requireCenterPair(BigDecimal lat, BigDecimal lng) {
        if ((lat == null) != (lng == null)) {
            throw new ConfigException("centerLat and centerLng must be given together");
        }
        if (lat != null) {
            latitude(lat, "centerLat");
            longitude(lng, "centerLng");
        }
    }

    /** The latitude rounded to the stored scale; fails outside -90..90. */
    public static BigDecimal latitude(BigDecimal lat, String field) {
        if (lat.compareTo(CityAreaConstants.MIN_LAT) < 0 || lat.compareTo(CityAreaConstants.MAX_LAT) > 0) {
            throw new ConfigException(field + " must be between -90 and 90");
        }
        return lat.setScale(CityAreaConstants.COORDINATE_SCALE, RoundingMode.HALF_UP);
    }

    /** The longitude rounded to the stored scale; fails outside -180..180. */
    public static BigDecimal longitude(BigDecimal lng, String field) {
        if (lng.compareTo(CityAreaConstants.MIN_LNG) < 0 || lng.compareTo(CityAreaConstants.MAX_LNG) > 0) {
            throw new ConfigException(field + " must be between -180 and 180");
        }
        return lng.setScale(CityAreaConstants.COORDINATE_SCALE, RoundingMode.HALF_UP);
    }

    /** The radius rounded to 2 decimals; fails outside 0.5..200 km. */
    public static BigDecimal radius(BigDecimal km) {
        if (km.compareTo(CityAreaConstants.MIN_RADIUS_KM) < 0 || km.compareTo(CityAreaConstants.MAX_RADIUS_KM) > 0) {
            throw new ConfigException("serviceRadiusKm must be between 0.5 and 200 km");
        }
        return km.setScale(CityAreaConstants.RADIUS_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * The boundary with each point checked and rounded; an empty list stays empty (no polygon).
     *
     * @throws ConfigException when there are fewer than 3 or more than 500 points, or a point is not a valid
     *                         {@code [lat, lng]} pair
     */
    public static List<List<BigDecimal>> boundary(List<List<BigDecimal>> points) {
        if (points == null || points.isEmpty()) {
            return List.of();
        }
        if (points.size() < CityAreaConstants.MIN_BOUNDARY_POINTS || points.size() > CityAreaConstants.MAX_BOUNDARY_POINTS) {
            throw new ConfigException("boundary must have between 3 and 500 points");
        }
        List<List<BigDecimal>> result = new ArrayList<>(points.size());
        for (int i = 0; i < points.size(); i++) {
            List<BigDecimal> p = points.get(i);
            if (p == null || p.size() != 2 || p.get(0) == null || p.get(1) == null) {
                throw new ConfigException("boundary point " + (i + 1) + " must be [lat, lng]");
            }
            result.add(List.of(latitude(p.get(0), "boundary point " + (i + 1) + " latitude"),
                    longitude(p.get(1), "boundary point " + (i + 1) + " longitude")));
        }
        return List.copyOf(result);
    }

    /** The tier, or null for a blank value. */
    public static CityTier tier(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return CityTier.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ConfigException("tier must be one of " + Arrays.toString(CityTier.values()));
        }
    }

    /** The service status; a missing or blank value is not allowed. */
    public static CityServiceStatus serviceStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ConfigException("serviceStatus must be one of " + Arrays.toString(CityServiceStatus.values()));
        }
        try {
            return CityServiceStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ConfigException("serviceStatus must be one of " + Arrays.toString(CityServiceStatus.values()));
        }
    }

    /** The trimmed location id, or null for a blank value. */
    public static String locationId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String v = raw.trim();
        if (v.length() > CityAreaConstants.MAX_LOCATION_ID_LENGTH) {
            throw new ConfigException("locationId must be at most 64 characters");
        }
        return v;
    }
}
