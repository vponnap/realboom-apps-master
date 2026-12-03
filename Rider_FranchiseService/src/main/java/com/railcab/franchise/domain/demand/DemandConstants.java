package com.railcab.franchise.domain.demand;

/** Messages of the demand votes. */
public final class DemandConstants {

    /** Prefix of the anonymous id that replaces a deleted account on its votes. */
    public static final String ERASED_VOTER_PREFIX = "erased:";
    public static final String VOTER_REQUIRED = "The person is required";
    public static final String SIGN_IN_REQUIRED = "Sign in to ask for service here";
    public static final String PLACE_NOT_FOUND = "That place is not offered";
    public static final String INTENT_REQUIRED = "Intent is required";
    public static final String PERIOD_INVALID = "The period must end after it starts";
    public static final String APPLICATION_NOT_OFFERED = "This organization does not offer that application";

    public static final String PLACE_QUERY_REQUIRED = "Give a point (lat and lng) or a city";
    public static final String POINT_INCOMPLETE = "Give both lat and lng";
    /** The place types a city name in a profile is matched against. */
    public static final java.util.Set<com.railcab.franchise.domain.location.LocationType> CITY_PLACE_TYPES = java.util.EnumSet.of(
            com.railcab.franchise.domain.location.LocationType.CITY, com.railcab.franchise.domain.location.LocationType.MUNICIPALITY,
            com.railcab.franchise.domain.location.LocationType.TOWN);
    /** Most places of a name read when matching a profile city. */
    public static final int CITY_NAME_CANDIDATES = 50;

    /** Longest window and repeat period of the demand alert, in days. */
    public static final int ALERT_MAX_DAYS = 365;
    /** Most addresses one demand alert goes to. */
    public static final int ALERT_MAX_RECIPIENTS = 10;

    private DemandConstants() {
    }
}
