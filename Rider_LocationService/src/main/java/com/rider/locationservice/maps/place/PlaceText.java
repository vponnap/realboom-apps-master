package com.rider.locationservice.maps.place;

import com.fasterxml.jackson.databind.JsonNode;
import com.rider.locationservice.maps.MapsConstants;
import com.rider.locationservice.maps.dto.PlaceSuggestion;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Pattern;

/** Small pure helpers the place providers share: reading text from JSON, naming a place, joining a label, the last-resort label. */
final class PlaceText {

    /** A Google plus code such as "7JCM+XX" or "7JCM+XX Hyderabad". */
    private static final Pattern PLUS_CODE = Pattern.compile("^[23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]{0,3}\\b.*",
            Pattern.CASE_INSENSITIVE);
    /** Minimum letters an address part needs to be worth showing as a name ("12 MG Road" yes, "8-2-293/82/A" no). */
    private static final int MIN_NAME_LETTERS = 3;

    private PlaceText() {
    }

    /** The text of a field, or null when it is missing, null or blank. */
    static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() || value.asText().isBlank() ? null : value.asText().trim();
    }

    static String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = text(node, field);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    /** The non-blank values joined with ", ", each value once (case-insensitive). */
    static String label(String... values) {
        StringJoiner joiner = new StringJoiner(", ");
        Set<String> seen = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isBlank() && seen.add(value.trim().toLowerCase(Locale.ROOT))) {
                joiner.add(value.trim());
            }
        }
        return joiner.toString();
    }

    /**
     * A short human name for a Photon feature: its own name, else "house number street", else the street, else the
     * locality / district / city it lies in. Null only when the feature carries none of these.
     */
    static String photonName(JsonNode props) {
        String name = text(props, "name");
        if (name != null) {
            return name;
        }
        String street = text(props, "street");
        String houseNumber = text(props, "housenumber");
        if (street != null) {
            return houseNumber == null ? street : houseNumber + " " + street;
        }
        return firstText(props, "locality", "district", "city", "town", "village", "county");
    }

    /** True when an address part is a real name: not a plus code and with at least a few letters. */
    static boolean isMeaningfulName(String part) {
        if (part == null || part.isBlank() || PLUS_CODE.matcher(part.trim()).matches()) {
            return false;
        }
        int letters = 0;
        for (int i = 0; i < part.length(); i++) {
            if (Character.isLetter(part.charAt(i))) {
                letters++;
            }
        }
        return letters >= MIN_NAME_LETTERS;
    }

    /** The first comma-separated part of an address that is a real name, or null. */
    static String firstMeaningfulSegment(String address) {
        if (address == null) {
            return null;
        }
        for (String part : address.split(",")) {
            if (isMeaningfulName(part)) {
                return part.trim();
            }
        }
        return null;
    }

    /** "Near 17.4400, 78.3489": the last-resort label when no provider knows a name for the point. */
    static String coordinateLabel(Double latitude, Double longitude) {
        return String.format(Locale.US, MapsConstants.NEAR_LABEL_FORMAT, latitude, longitude);
    }

    /** A place that is only its coordinates, used when every provider has nothing for the point or is unavailable. */
    static PlaceSuggestion coordinatesOnly(Double latitude, Double longitude) {
        String coords = coordinateLabel(latitude, longitude);
        return PlaceSuggestion.builder().name(coords).label(coords).latitude(latitude).longitude(longitude).build();
    }

    /** True when the place has a real name (not the coordinates-only fallback). */
    static boolean isNamed(PlaceSuggestion place) {
        return place != null && place.getName() != null && !place.getName().equals(
                coordinateLabel(place.getLatitude(), place.getLongitude()));
    }
}
