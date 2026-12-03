package com.railcab.reports.configuration.observability;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import com.railcab.reports.constants.ReportsConstants;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER = ReportsConstants.HEADER_CORRELATION_ID;
    public static final String LEGACY_HEADER = "X-Correlation-Id";
    public static final String REQUEST_ATTR = "correlationId";
    private static final String MDC_KEY = "correlationId";
    private static final Pattern SAFE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._\\-]{1,128}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String id = request.getHeader(HEADER);
        if (!StringUtils.hasText(id)) {
            id = request.getHeader(LEGACY_HEADER);
        }
        if (!StringUtils.hasText(id)) {
            id = UUID.randomUUID().toString();
        } else {
            id = id.trim();
            if (!SAFE_ID_PATTERN.matcher(id).matches()) {
                id = UUID.randomUUID().toString();
            }
        }
        request.setAttribute(REQUEST_ATTR, id);
        MDC.put(MDC_KEY, id);
        MDC.put("requestId", id);
        response.setHeader(HEADER, id);
        response.setHeader(LEGACY_HEADER, id);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
            MDC.remove("requestId");
        }
    }
}
