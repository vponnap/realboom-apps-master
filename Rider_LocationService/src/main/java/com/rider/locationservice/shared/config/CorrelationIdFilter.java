package com.rider.locationservice.shared.config;

import com.rider.locationservice.shared.LocationCommonConstants;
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
 * Reads {@code X-Correlation-Id} from the inbound request (or mints one if a caller — e.g.
 * direct ops traffic — didn't send one), puts it in MDC for the duration of the request so
 * every log line can include it (see {@code logging.pattern.level}), and echoes it back on the
 * response. Mirrors Rider_RideService's/Rider_PricingService's {@code CorrelationIdFilter}
 * exactly; this service is called synchronously by RideService (route lookup) and Dispatch
 * (nearby-driver search) on their own hot paths, so this is what ties this service's logs back
 * to the originating ride/dispatch request. Never forwarded onward — the only outbound calls
 * from here are to third-party maps providers (Photon/OSRM/Google), not other Rider services.
 */
@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER = LocationCommonConstants.CORRELATION_ID_HEADER;
    public static final String MDC_KEY = LocationCommonConstants.CORRELATION_ID_MDC_KEY;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String correlationId = request.getHeader(HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        MDC.put(MDC_KEY, correlationId);
        response.setHeader(HEADER, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
