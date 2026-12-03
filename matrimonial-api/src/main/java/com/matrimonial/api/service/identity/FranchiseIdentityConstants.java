package com.matrimonial.api.service.identity;

/** Fixed values of the Rider_FranchiseService integration: its internal API (service token only). */
public final class FranchiseIdentityConstants {

    /** Franchise-code lookup; answers {@code FranchiseRef(found, franchiseId, code, applications)} in the usual envelope. */
    public static final String BY_CODE_PATH = "/api/v1/franchise/internal/by-code/{code}";
    public static final String TENANT_PARAM = "tenantId";
    public static final String APPLICATION_PARAM = "applicationCode";
    /** Resilient-caller name of the lookup client. */
    public static final String CALLER = "franchise-lookup";

    private FranchiseIdentityConstants() {
    }
}
