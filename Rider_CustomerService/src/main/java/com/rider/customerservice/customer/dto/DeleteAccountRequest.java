package com.rider.customerservice.customer.dto;

/**
 * Ported from Rider_BookingsAPI's {@code DELETE /users/{userId}} body. {@code phoneNumber}
 * is a required confirmation check (compared against the stored customer's phone number,
 * last-10-digits, same as the monolith's {@code digits(...)} comparison); {@code reason} is
 * optional and, as in the monolith, is accepted but not persisted anywhere.
 */
public record DeleteAccountRequest(
        String phoneNumber,
        String reason
) {
}
