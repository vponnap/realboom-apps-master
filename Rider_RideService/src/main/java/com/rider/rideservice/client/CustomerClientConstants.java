package com.rider.rideservice.client;

/** Wire constants for calls to Rider_CustomerService. */
public final class CustomerClientConstants {

    /** Shared service-to-service authentication header. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";

    /** Internal emergency-contact lookup, relative to the customer base URL (which already ends in /api/v1). */
    public static final String EMERGENCY_CONTACT_PATH = "/internal/customers/{customerId}/emergency-contact";

    /**
     * Internal customer read (service token, organization from X-Tenant-Id), relative to the customer base URL; Ride
     * reads only the customer's own {@code phoneNumber} from it.
     */
    public static final String CUSTOMER_PATH = "/internal/admin/customers/{customerId}";

    private CustomerClientConstants() {
    }
}
