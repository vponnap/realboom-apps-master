package com.rider.locationservice.maps;

import java.time.Duration;

/** Fixed paths, provider names and limits of the external maps providers (Photon, OSRM, Google). */
public final class MapsConstants {

    /** Route provider bean names, matched against {@code rider.maps.route-provider}. */
    public static final String PROVIDER_OSRM = "osrm";
    public static final String PROVIDER_GOOGLE = "google";
    /** Place provider key for Photon (the place providers use the same "google" key as the route providers). */
    public static final String PROVIDER_PHOTON = "photon";
    /** Bean names of the place providers; they differ from the route providers' ("osrm", "google"), which Spring would clash with. */
    public static final String PLACE_BEAN_PHOTON = "photonPlaceProvider";
    public static final String PLACE_BEAN_GOOGLE = "googlePlaceProvider";

    /** Photon endpoints. */
    public static final String PHOTON_SEARCH_PATH = "/api";
    public static final String PHOTON_REVERSE_PATH = "/reverse";

    /** OSRM route endpoint and its "no route" code. */
    public static final String OSRM_ROUTE_PATH = "/route/v1/driving/";
    public static final String OSRM_CODE_NO_ROUTE = "NoRoute";
    /** OSRM query parameters: full GeoJSON geometry, or none at all when only distance and duration are needed. */
    public static final String OSRM_PARAM_OVERVIEW = "overview";
    public static final String OSRM_PARAM_GEOMETRIES = "geometries";
    public static final String OSRM_OVERVIEW_FULL = "full";
    public static final String OSRM_OVERVIEW_NONE = "false";
    public static final String OSRM_GEOMETRIES_GEOJSON = "geojson";

    /** Google Routes API (computeRoutes): path, the headers it reads, the fields asked for and the travel mode. */
    public static final String GOOGLE_ROUTES_PATH = "/directions/v2:computeRoutes";
    public static final String GOOGLE_API_KEY_HEADER = "X-Goog-Api-Key";
    public static final String GOOGLE_FIELD_MASK_HEADER = "X-Goog-FieldMask";
    public static final String GOOGLE_ROUTES_FIELD_MASK = "routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline";
    /** Field mask when only distance and duration are needed (no polyline: smaller response). */
    public static final String GOOGLE_ROUTES_SUMMARY_FIELD_MASK = "routes.distanceMeters,routes.duration";
    public static final String GOOGLE_TRAVEL_MODE_DRIVE = "DRIVE";

    /** Google Places API (New) text search: path and the fields asked for (only what the service reads). */
    public static final String GOOGLE_PLACES_SEARCH_PATH = "/v1/places:searchText";
    public static final String GOOGLE_PLACES_FIELD_MASK = "places.displayName,places.formattedAddress,places.location,places.addressComponents";

    /** Google Geocoding API (reverse geocoding): path and the statuses the service tells apart. */
    public static final String GOOGLE_GEOCODE_PATH = "/maps/api/geocode/json";
    public static final String GOOGLE_GEOCODE_STATUS_OK = "OK";
    public static final String GOOGLE_GEOCODE_STATUS_ZERO_RESULTS = "ZERO_RESULTS";

    /** Google address component types read into city, state and country. */
    public static final String ADDRESS_TYPE_CITY = "locality";
    public static final String ADDRESS_TYPE_POSTAL_TOWN = "postal_town";
    public static final String ADDRESS_TYPE_DISTRICT = "administrative_area_level_2";
    public static final String ADDRESS_TYPE_STATE = "administrative_area_level_1";
    public static final String ADDRESS_TYPE_COUNTRY = "country";

    /** Resilience4j circuit breaker and bulkhead instance names (resilience4j.*.instances.<name> in the properties). */
    public static final String GUARD_OSRM_ROUTE = "osrmRoute";
    public static final String GUARD_GOOGLE_ROUTE = "googleRoute";

    /** Redis route-summary cache: key prefix ({@code route:summary:<provider>:<pickup>;<drop>}) and value separator. */
    public static final String ROUTE_CACHE_KEY_PREFIX = "route:summary:";
    public static final String ROUTE_CACHE_VALUE_SEPARATOR = ",";

    /** Place search: minimum query length, and results fetched without and with a country filter. */
    public static final int MIN_SEARCH_QUERY_LENGTH = 2;
    public static final int SEARCH_FETCH_LIMIT = 8;
    public static final int SEARCH_FETCH_LIMIT_FILTERED = 20;

    /** A fallback from Google to Photon/OSRM is logged at most once per this interval, never once per request. */
    public static final Duration FALLBACK_WARNING_INTERVAL = Duration.ofMinutes(1);

    /** Photon: names in English, so the country filter ("India") and labels match whatever the local script is. */
    public static final String PHOTON_PARAM_LANG = "lang";
    public static final String PHOTON_LANG = "en";

    /** Last-resort label of a point no provider could name: "Near 17.4400, 78.3489". */
    public static final String NEAR_LABEL_FORMAT = "Near %.4f, %.4f";

    /** Google reverse-geocode result type of a bare plus code ("7JCM+XX"), never shown as a place name. */
    public static final String GOOGLE_TYPE_PLUS_CODE = "plus_code";
    /** Address component types tried, in order, for a short place name when the address's first part is only a number. */
    public static final String[] GOOGLE_NAME_COMPONENT_TYPES = {
            "point_of_interest", "establishment", "premise", "route", "neighborhood",
            "sublocality_level_2", "sublocality_level_1", "sublocality", "locality"};

    /**
     * Speed (km per minute, about 30 km/h in a city) used to estimate a duration when a route provider answers with a
     * distance but no duration, so the app never shows "0 min" for a real trip; also the straight-line estimate's speed.
     */
    public static final double FALLBACK_SPEED_KM_PER_MINUTE = 0.5;

    private MapsConstants() {
    }
}
