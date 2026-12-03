package com.rider.admin.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.shared.exception.riderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.codec.CodecException;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.UnsupportedMediaTypeException;
import org.springframework.web.reactive.function.client.WebClientException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import reactor.core.publisher.Mono;

import java.util.function.Supplier;

/**
 * Translates errors from sibling services' internal admin APIs (RideService, Dispatch, Pricing,
 * CustomerService, PaymentService) into Admin's own riderException, keeping the upstream status
 * and message ("Ride not found", "Fare can only be overridden..."), so the admin UI shows the real
 * reason instead of a generic 500.
 */
public final class InternalApiErrors {

    private static final Logger log = LoggerFactory.getLogger(InternalApiErrors.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private InternalApiErrors() {
    }

    public static <T> T call(String service, Supplier<T> call) {
        try {
            return call.get();
        } catch (WebClientResponseException e) {
            throw translate(service, e);
        } catch (DownstreamUnavailableException e) {
            throw unavailable(service, e);
        } catch (WebClientRequestException e) {
            // Never reached the service (refused, reset, unknown host): the outage, not a bug in Admin. The cause is logged once, briefly.
            log.warn("{} could not be reached: {}", service, e.getClass().getSimpleName());
            throw new riderException(service + " is temporarily unavailable (connection problem); please try again shortly",
                    HttpStatus.SERVICE_UNAVAILABLE);
        } catch (CodecException | UnsupportedMediaTypeException | WebClientException e) {
            // The service answered, but with something Admin cannot read (a changed format, an HTML error page).
            log.warn("{} sent an answer Admin could not read: {}", service, e.getClass().getSimpleName());
            throw new riderException(service + " sent an answer Admin could not read", HttpStatus.BAD_GATEWAY);
        }
    }

    /** A read: timeouts and transient failures are retried under {@code caller}'s profile. */
    public static <T> T get(String service, ResilientCaller caller, Supplier<Mono<T>> request) {
        return call(service, () -> caller.callBlocking(request, Idempotency.SAFE));
    }

    /** A write with no idempotency key: never retried, because a timeout may already have committed. */
    public static <T> T post(String service, ResilientCaller caller, Supplier<Mono<T>> request) {
        return call(service, () -> caller.callBlocking(request, Idempotency.UNSAFE));
    }

    /** A write that carries an idempotency key the callee honours, so it may be retried. */
    public static <T> T postIdempotent(String service, ResilientCaller caller, Supplier<Mono<T>> request) {
        return call(service, () -> caller.callBlocking(request, Idempotency.SAFE));
    }

    /** 503 to the admin UI: the downstream gave no answer (timeout, retries exhausted, breaker open, overloaded). */
    public static riderException unavailable(String service, DownstreamUnavailableException e) {
        return new riderException(service + " is temporarily unavailable (" + e.reason() + "); please try again shortly",
                HttpStatus.SERVICE_UNAVAILABLE);
    }

    public static riderException translate(String service, WebClientResponseException e) {
        String message = message(e);
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        if (status == HttpStatus.NOT_FOUND) {
            return new riderException(message != null ? message : service + ": not found", HttpStatus.NOT_FOUND);
        }
        if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.CONFLICT) {
            return new riderException(message != null ? message : service + " rejected the request", status);
        }
        if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
            // A service-token mismatch is a deployment problem, not the admin user's fault.
            return new riderException(service + " rejected Admin's service credentials (check RIDER_INTERNAL_SERVICE_TOKEN)",
                    HttpStatus.BAD_GATEWAY);
        }
        return new riderException(service + " is unavailable (" + e.getStatusCode().value() + ")", HttpStatus.BAD_GATEWAY);
    }

    private static String message(WebClientResponseException e) {
        try {
            JsonNode body = MAPPER.readTree(e.getResponseBodyAsString());
            for (String field : new String[]{"errorMsg", "error", "message"}) {
                if (body.hasNonNull(field) && !body.get(field).asText().isBlank()) {
                    return body.get(field).asText();
                }
            }
        } catch (Exception ignored) {
            // non-JSON body
        }
        return null;
    }
}
