package com.rider.rideservice.shared.idempotency;

/** Fixed values of the idempotency filter registration. */
final class IdempotencyConstants {

    /** Requests under this pattern are de-duplicated by their Idempotency-Key. */
    static final String URL_PATTERN = "/api/v1/ride/rides/*";
    static final String FILTER_NAME = "idempotencyFilter";

    private IdempotencyConstants() {
    }
}
