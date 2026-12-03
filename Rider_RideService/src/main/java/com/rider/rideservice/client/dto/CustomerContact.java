package com.rider.rideservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The part of Rider_CustomerService's {@code GET /internal/admin/customers/{customerId}} answer Ride reads: the
 * customer's own phone (E.164 as stored). Every other field is ignored.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerContact(String id, String phoneNumber) {}
