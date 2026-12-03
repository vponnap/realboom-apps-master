package com.rider.customerservice.customer;

import com.rider.customerservice.shared.constants.ApiPathConstants;

import java.util.Set;

/** Fixed values of the customer-profile feature. */
public final class CustomerConstants {

    private CustomerConstants() {
    }

    /** Base path of the customer-profile API. */
    public static final String CUSTOMERS_PATH = ApiPathConstants.CUSTOMER_API_BASE + "/customers";
    /** Base path of the internal (service-token) customer API. */
    public static final String INTERNAL_CUSTOMERS_PATH = ApiPathConstants.INTERNAL_API_BASE + "/customers";

    /** Onboarding status of every profile this service creates (and shown when a profile has none). */
    public static final String DEFAULT_ONBOARDING_STATUS = "READY_TO_RIDE";

    /**
     * Mirrors Rider_DMS's own defaults (railcab.dms.validation.max-file-size-bytes /
     * allowed-content-types) so obviously-bad input is rejected locally with a clear
     * message instead of round-tripping to DMS to find out. DMS still re-validates
     * independently and remains the authority; this is a fast-fail convenience only.
     */
    public static final long MAX_PROFILE_IMAGE_SIZE_BYTES = 10L * 1024 * 1024;
    public static final Set<String> ALLOWED_PROFILE_IMAGE_CONTENT_TYPES =
            Set.of("image/png", "image/jpeg", "image/webp");
}
