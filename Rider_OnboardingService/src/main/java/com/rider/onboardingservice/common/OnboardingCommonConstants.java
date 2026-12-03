package com.rider.onboardingservice.common;

/** Fixed wire values shared by more than one feature of this service (inbound filters and outbound clients). */
public final class OnboardingCommonConstants {

    /** Shared service-to-service credential header. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Gateway forward-key header that Rider_DMS requires on every call. */
    public static final String GATEWAY_TOKEN_HEADER = "X-Gateway-Token";
    /** Header naming the organization a service-to-service call is made for (sent with the service token only). */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    /** Scheme prefix of a bearer {@code Authorization} header. */
    public static final String BEARER_PREFIX = "Bearer ";
    /** JWT claim holding the caller's role. */
    public static final String ROLE_CLAIM = "role";
    /** Subject of the service-identity tokens this service mints for its outbound calls. */
    public static final String SERVICE_TOKEN_SUBJECT = "rider-onboarding-service";

    private OnboardingCommonConstants() {
    }
}
