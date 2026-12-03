package com.rider.rideservice.shared.exception;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.shared.dto.ResponseObject;
import lombok.extern.slf4j.Slf4j;
import com.rider.rideservice.model.RideConstants;
import com.rider.rideservice.serviceability.RideNotServiceableException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.stream.Collectors;

/**
 * Central mapping from exceptions to the {@link ResponseObject} error envelope every endpoint
 * in this service returns on failure (status=false, object=null, errorMsg=...) — keeps every
 * controller free of its own try/catch for these common cases.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /** Bean-validation (@Valid) failures — 400, with a field:message summary for every invalid field. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ResponseObject> handleValidationException(MethodArgumentNotValidException ex) {
        String errorMsg = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(errorMsg).build());
    }

    /** Malformed/unparseable JSON request body — 400 with a generic message (never echoes parser internals). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ResponseObject> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg("Request body is missing or malformed.").build());
    }

    /** Domain/state-transition failure raised deliberately by a service — 400 with the exception's own message. */
    @ExceptionHandler(BookingException.class)
    public ResponseEntity<ResponseObject> handleBookingException(BookingException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    /**
     * Booking refused because of where it is (pickup not serviceable, drop outside the area, pickup restricted) — 422
     * with the refusal code in {@code errorCode}, which the customer app translates.
     */
    @ExceptionHandler(RideNotServiceableException.class)
    public ResponseEntity<ResponseObject> handleNotServiceable(RideNotServiceableException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(ResponseObject.builder()
                .status(false).object(ex.getDetails()).errorMsg(ex.getMessage()).errorCode(ex.getErrorCode()).build());
    }

    /**
     * A trip/early-drop/share rule refused the request: the exception's own status (403, 409, 422, 503) with its code in
     * {@code errorCode} and, for the distance rules, {@code distanceMeters}/{@code radiusMeters}.
     */
    @ExceptionHandler(RideRuleException.class)
    public ResponseEntity<ResponseObject> handleRideRule(RideRuleException ex) {
        return ResponseEntity.status(ex.getStatus()).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).errorCode(ex.getErrorCode())
                .distanceMeters(ex.getDistanceMeters()).radiusMeters(ex.getRadiusMeters()).build());
    }

    /** Too many wrong attempts (e.g. start-ride OTP) — 429 with Retry-After. */
    @ExceptionHandler(TooManyAttemptsException.class)
    public ResponseEntity<ResponseObject> handleTooManyAttempts(TooManyAttemptsException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(ResponseObject.builder().status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    /** Request conflicts with current ride state (duplicate active ride, driver busy) — 409. */
    @ExceptionHandler(RideConflictException.class)
    public ResponseEntity<ResponseObject> handleRideConflict(RideConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    /**
     * A concurrent request won the race on the one-active-ride-per-customer / per-driver unique
     * index — 409. Any other integrity violation keeps its previous behaviour (500, logged).
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ResponseObject> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        String detail = String.valueOf(ex.getMostSpecificCause().getMessage());
        if (RideConstants.ACTIVE_RIDE_INDEX_NAMES.stream().anyMatch(detail::contains)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseObject.builder()
                    .status(false).object(null)
                    .errorMsg("A ride is already in progress for this customer or driver.").build());
        }
        return handleGenericException(ex);
    }

    /**
     * JPA @Version conflict — two writers raced past the Redis lock (or the lock's TTL expired
     * mid-operation and a second holder proceeded). Defense in depth on top of RideLockService's
     * fencing token/lease renewal, not the primary guard: 409 tells the client to simply retry,
     * same "safe to retry" contract as RideLockService's own BookingException on contention.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ResponseObject> handleOptimisticLockingFailure(OptimisticLockingFailureException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseObject.builder()
                .status(false).object(null)
                .errorMsg("This ride was updated concurrently by another request. Please retry.")
                .build());
    }

    /** No ride/resource with the requested id — 404. */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ResponseObject> handleNotFoundException(NotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    /**
     * Explicit status raised by a controller/service (e.g. internal admin ride endpoints' 404/409/400) —
     * honored as-is. Without this, the catch-all below would turn every one of them into a 500.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ResponseObject> handleResponseStatusException(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(ResponseObject.builder()
                .status(false).object(null)
                .errorMsg(ex.getReason() != null ? ex.getReason() : ex.getStatusCode().toString())
                .build());
    }

    /** No/invalid JWT on an endpoint that requires one — 401. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ResponseObject> handleAuthenticationException(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ResponseObject.builder()
                .status(false).object(null)
                .errorMsg("Authentication required. Please login.")
                .build());
    }

    /** Authenticated but not authorized for this ride/action (e.g. not a participant) — 403. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ResponseObject> handleAccessDeniedException(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ResponseObject.builder()
                .status(false).object(null)
                .errorMsg(ex.getMessage() != null ? ex.getMessage()
                        : "Access denied. You do not have permission for this action.")
                .build());
    }

    /** A downstream (e.g. Pricing) timed out, kept failing or is shed by its breaker — 503, not a generic 500. */
    @ExceptionHandler(DownstreamUnavailableException.class)
    public ResponseEntity<ResponseObject> handleDownstreamUnavailable(DownstreamUnavailableException ex) {
        log.warn("Downstream unavailable: {} ({})", ex.downstream(), ex.reason());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ResponseObject.builder()
                .status(false).object(null)
                .errorMsg("A required service is temporarily unavailable. Please try again shortly.")
                .build());
    }

    /** Catch-all fallback — 500, logged at ERROR with the full stack trace; response body never leaks internals. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResponseObject> handleGenericException(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ResponseObject.builder()
                .status(false).object(null)
                .errorMsg("An unexpected error occurred. Please try again.")
                .build());
    }
}
