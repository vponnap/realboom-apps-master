package com.matrimonial.api.config;

import com.matrimonial.api.util.ServiceCallConstants;
import com.matrimonial.api.util.SecurityConstants;

/** Wire-level constants for service-to-service calls into this API. */
public final class InternalServiceConstants {

    /** Header carrying the shared service credential. Never given to browser or mobile clients. */
    public static final String SERVICE_TOKEN_HEADER = ServiceCallConstants.SERVICE_TOKEN_HEADER;

    /** Every path reachable only by another Rider service. */
    public static final String INTERNAL_PATH_PATTERN = ApiPaths.INTERNAL_PATTERN;

    public static final String SERVICE_AUTHORITY = SecurityConstants.SERVICE_AUTHORITY;
    public static final String SERVICE_PRINCIPAL = "internal-service";

    private InternalServiceConstants() {
    }
}
