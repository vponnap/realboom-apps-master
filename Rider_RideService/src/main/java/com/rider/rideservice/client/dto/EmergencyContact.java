package com.rider.rideservice.client.dto;

/**
 * A customer's emergency (trusted) contact as stored by Rider_CustomerService, which today holds
 * a single contact per customer.
 *
 * @param name  display name, may be null
 * @param phone E.164 or local phone number the SMS is sent to; never logged
 */
public record EmergencyContact(String name, String phone) {
}
