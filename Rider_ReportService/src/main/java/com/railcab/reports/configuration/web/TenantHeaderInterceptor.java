package com.railcab.reports.configuration.web;


import org.springframework.http.MediaType;
import com.railcab.reports.security.GatewaySecurityConstants;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class TenantHeaderInterceptor implements HandlerInterceptor {

    private static final Set<String> EXCLUDED_PREFIXES = Set.of("/api-docs", "/swagger-ui");

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String uri = request.getRequestURI();
        for (String prefix : EXCLUDED_PREFIXES) {
            if (uri.startsWith(prefix)) {
                return true;
            }
        }
        if (!uri.startsWith("/api/v1/")) {
            return true;
        }
        String tenantId = request.getHeader(GatewaySecurityConstants.TENANT_ID_HEADER);
        String authTenantId = (String) request.getAttribute("authTenantId");
        if (tenantId == null || tenantId.isBlank()) {
            if (authTenantId != null && !authTenantId.isBlank()) {
                tenantId = authTenantId;
            }
        }
        if (tenantId == null || tenantId.isBlank()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(GatewaySecurityConstants.TENANT_REQUIRED_BODY);
            return false;
        }
        if (authTenantId != null && !authTenantId.equals(tenantId)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"success\":false,\"message\":\"Tenant mismatch between header and token claim.\"}");
            return false;
        }
        return true;
    }
}

