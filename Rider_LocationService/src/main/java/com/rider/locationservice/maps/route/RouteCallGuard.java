package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.RouteProperties;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Runs a route provider call through its Resilience4j bulkhead and circuit breaker (configured under
 * {@code resilience4j.bulkhead.instances.<name>} and {@code resilience4j.circuitbreaker.instances.<name>}), and holds the
 * call timeout. A rejected call (breaker open, bulkhead full) throws, and the provider answers with its straight-line
 * estimate as it does for any other failure. The bulkhead sits outside the breaker so a full bulkhead is not counted
 * as a provider failure.
 */
@Component
public class RouteCallGuard {

    private final CircuitBreakerRegistry circuitBreakers;
    private final BulkheadRegistry bulkheads;
    private final Duration callTimeout;

    public RouteCallGuard(CircuitBreakerRegistry circuitBreakers, BulkheadRegistry bulkheads, RouteProperties properties) {
        this.circuitBreakers = circuitBreakers;
        this.bulkheads = bulkheads;
        this.callTimeout = Duration.ofMillis(properties.getCallTimeoutMs());
    }

    /** Runs {@code call} guarded by the breaker and bulkhead named {@code name}. */
    public <T> T call(String name, Supplier<T> call) {
        CircuitBreaker breaker = circuitBreakers.circuitBreaker(name);
        Bulkhead bulkhead = bulkheads.bulkhead(name);
        return Bulkhead.decorateSupplier(bulkhead, CircuitBreaker.decorateSupplier(breaker, call)).get();
    }

    /** Longest one provider call may block. */
    public Duration callTimeout() {
        return callTimeout;
    }
}
