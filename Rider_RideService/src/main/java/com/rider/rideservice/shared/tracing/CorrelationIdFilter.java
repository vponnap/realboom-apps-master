package com.rider.rideservice.shared.tracing;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Reads {@code X-Correlation-Id} from the inbound request (or mints one if absent), puts it in
 * MDC for the duration of the request so every log line emitted while handling it can include
 * it (see {@code logging.pattern.level} in application.properties), and echoes it back on the
 * response. {@link com.rider.rideservice.config.WebClientConfig}'s outbound
 * {@code ExchangeFilterFunction} forwards the same id to Pricing/Location/Dispatch/NMS, so a
 * single id ties together every service a ride operation touches.
 * <p>
 * This is deliberately NOT full distributed tracing (no span/trace hierarchy, no sampling, no
 * trace-backend export to Zipkin/Jaeger) — it is the low-cost, code-only half of that: a
 * request-scoped correlation id that makes grep-across-service-logs actually possible today.
 * A real tracing backend (Micrometer Tracing + Zipkin/Jaeger, deployed the same way Kafka's
 * broker is) is the natural next step and is intentionally out of scope here since it requires
 * new infrastructure, not just code.
 */
@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String correlationId = request.getHeader(TracingConstants.CORRELATION_HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        MDC.put(TracingConstants.CORRELATION_MDC_KEY, correlationId);
        response.setHeader(TracingConstants.CORRELATION_HEADER, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(TracingConstants.CORRELATION_MDC_KEY);
        }
    }
}
