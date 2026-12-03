package com.railcab.franchise.adapter.in.web;

/** Paths and texts of the franchise API. */
public final class WebConstants {

    /** Base path of the franchise API; the gateway routes it by service id. */
    public static final String BASE = "/api/v1/franchise";

    /** Base path of the service-to-service API (service token only, blocked at the gateway). */
    public static final String INTERNAL_BASE = BASE + "/internal";

    /** The organization a service-to-service call is for (required on the endpoints that read it; never defaulted). */
    public static final String TENANT_HEADER = "X-Tenant-Id";

    public static final String NO_ORGANIZATION ="The caller is not associated with an organization";

    /** Header that makes a repeated payout request answer the same payout (forwarded to the wallet). */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    public static final String NO_PLACE_AT_POINT = "No place contains this point";

    /** The place types a request may name, as a regular expression; kept equal to the {@code LocationType} constants by a test. */
    public static final String LOCATION_TYPE_PATTERN = "(?i)^(STATE|DISTRICT|CITY|MUNICIPALITY|TOWN|MANDAL|WARD|VILLAGE|PINCODE)?$";

    public static final String LOCATION_TYPE_MESSAGE = "must be a place type: STATE, DISTRICT, CITY, MUNICIPALITY, TOWN, MANDAL, WARD, VILLAGE or PINCODE";

    private WebConstants() {
    }
}
