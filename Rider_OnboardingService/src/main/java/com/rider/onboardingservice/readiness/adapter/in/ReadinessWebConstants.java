package com.rider.onboardingservice.readiness.adapter.in;

import com.rider.onboardingservice.security.SecurityConstants;

/** Wire values of the internal readiness endpoint. */
public final class ReadinessWebConstants {

    /** Under the service-identity internal prefix guarded by {@code JwtAuthFilter} (SERVICE role only). */
    public static final String READINESS_PATH = SecurityConstants.INTERNAL_PATH_PREFIX + "/readiness";

    public static final String PARAM_APPLICATION_CODE = "applicationCode";
    public static final String PARAM_TENANT_ID = "tenantId";

    /** 400 message when a parameter is missing or blank. */
    public static final String MSG_PARAMS_REQUIRED = "applicationCode and tenantId are required.";

    private ReadinessWebConstants() {
    }
}
