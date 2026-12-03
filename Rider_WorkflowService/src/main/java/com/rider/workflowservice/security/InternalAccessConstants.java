package com.rider.workflowservice.security;

/** Fixed values of the service-to-service (internal) endpoints. */
public final class InternalAccessConstants {

    /**
     * Servlet-path prefix of the endpoints only a backend service may call. {@link JwtAuthFilter} refuses every
     * caller that is not a verified {@code SERVICE} token here, and the gateway answers 404 for it (see the gateway's
     * {@code WorkflowRouteConstants}). Not in the privilege catalog, like the other internal endpoints.
     */
    public static final String INTERNAL_PATH_PREFIX = "/api/v1/workflow/internal";

    /** 403 message for a caller that is not a backend service. */
    public static final String MSG_SERVICE_ONLY = "This endpoint is for backend services only.";

    private InternalAccessConstants() {
    }
}
