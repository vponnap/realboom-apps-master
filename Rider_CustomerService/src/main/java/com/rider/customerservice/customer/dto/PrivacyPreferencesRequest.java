package com.rider.customerservice.customer.dto;

/**
 * Ported from Rider_BookingsAPI's {@code PUT /users/{userId}/privacy-preferences} body
 * (there a raw {@code Map<String, Boolean>} keyed by these four field names). All fields
 * are optional/partial-update — only non-null fields are applied, matching this service's
 * established {@code updateProfile} partial-update idiom (see CustomerService javadoc).
 */
public record PrivacyPreferencesRequest(
        Boolean loginAlerts,
        Boolean personalizedOffers,
        Boolean usageAnalytics,
        Boolean locationHistory
) {
}
