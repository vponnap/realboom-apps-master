package com.rider.admin.audit.filter;

import com.rider.admin.audit.AuditConstants;
import com.rider.admin.audit.context.AuditHttpContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Captures the HTTP metadata (method, path, request id, user agent) that {@code AuditService.log()} attaches to
 * domain audit events. Request/response bodies are not captured here: the gateway already records them, redacted,
 * in the central audit service.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AuditCaptureFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(AuditConstants.AUDITED_PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String requestId = request.getHeader(AuditConstants.REQUEST_ID_HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        AuditHttpContext ctx = AuditHttpContext.current();
        ctx.setMethod(request.getMethod());
        ctx.setEndpoint(request.getRequestURI());
        ctx.setRequestId(requestId);
        ctx.setUserAgent(request.getHeader("User-Agent"));
        try {
            chain.doFilter(request, response);
        } finally {
            AuditHttpContext.clear();
        }
    }
}
