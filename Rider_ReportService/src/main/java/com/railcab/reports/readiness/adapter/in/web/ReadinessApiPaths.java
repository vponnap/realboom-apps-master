package com.railcab.reports.readiness.adapter.in.web;

import com.railcab.reports.security.GatewaySecurityConstants;

/**
 * Path, parameters and messages of the internal readiness endpoint. It is service-token only and deliberately not in
 * {@code privilege.json} (internal endpoints are not in the catalogue; the gateway must not route them).
 */
public final class ReadinessApiPaths {

    /** {@code /api/v1/reports/internal} */
    public static final String BASE = GatewaySecurityConstants.INTERNAL_PATH_PREFIX;
    public static final String READINESS = "/readiness";
    public static final String APPLICATION_PARAM = "applicationCode";
    public static final String TENANT_PARAM = "tenantId";

    /** Longest application code accepted. */
    public static final int MAX_CODE_LENGTH = 64;
    /** A valid organization id: letters, digits, dot, underscore, dash, at most 64 characters. */
    public static final String TENANT_ID_PATTERN = "[A-Za-z0-9._-]{1,64}";

    public static final String TAG = "Readiness (internal)";
    public static final String MSG_EVALUATED = "Readiness evaluated";
    public static final String MSG_REQUIRED = " is required";
    public static final String MSG_TOO_LONG = " is too long";
    public static final String MSG_INVALID_TENANT = " is not a valid organization id";

    private ReadinessApiPaths() {
    }
}
