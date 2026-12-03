package com.rider.customerservice.customer.dto;

/**
 * Service-to-service view of a customer's emergency contact, used by Rider_RideService to alert
 * the contact when an SOS is raised. Carries only what the alert needs; the ride-start/end
 * notification flags are deliberately not exposed.
 *
 * @param name  the contact's display name, or {@code null} when none was stored
 * @param phone the contact's phone number, never blank
 */
public record EmergencyContactLookupResponse(String name, String phone) {
}
