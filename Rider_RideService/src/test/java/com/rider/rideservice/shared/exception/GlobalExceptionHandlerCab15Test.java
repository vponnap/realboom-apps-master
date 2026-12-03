package com.rider.rideservice.shared.exception;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

/** HTTP mapping of the new strictness: 429 for OTP lockout, 409 for active-ride conflicts. */
class GlobalExceptionHandlerCab15Test {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void tooManyAttempts_is429WithRetryAfter() {
        var response = handler.handleTooManyAttempts(new TooManyAttemptsException("locked", 90));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("90");
        assertThat(response.getBody().getErrorMsg()).isEqualTo("locked");
    }

    @Test
    void rideConflict_is409() {
        var response = handler.handleRideConflict(new RideConflictException("busy"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void lostRaceOnTheActiveRideIndexes_is409_notA500() {
        var customer = handler.handleDataIntegrityViolation(new DataIntegrityViolationException("x",
                new RuntimeException("duplicate key value violates unique constraint \"uq_ride_requests_active_customer\"")));
        var driver = handler.handleDataIntegrityViolation(new DataIntegrityViolationException("x",
                new RuntimeException("duplicate key value violates unique constraint \"uq_ride_requests_active_driver\"")));

        assertThat(customer.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(driver.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void otherIntegrityViolations_keepTheirPreviousBehaviour() {
        var response = handler.handleDataIntegrityViolation(new DataIntegrityViolationException("x",
                new RuntimeException("null value in column")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
