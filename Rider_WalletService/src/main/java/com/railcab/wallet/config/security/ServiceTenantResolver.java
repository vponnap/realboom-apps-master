package com.railcab.wallet.config.security;

import java.util.regex.Pattern;

/**
 * Decides which organization an authenticated internal (service) call acts for. Pure: the caller has already verified
 * the service credential, so the header is trusted to name an organization but is still validated for shape.
 */
final class ServiceTenantResolver {

    private static final Pattern VALID = Pattern.compile(SecurityConstants.TENANT_ID_PATTERN);

    private ServiceTenantResolver() {
    }

    /**
     * @param tokenTenant   {@code tenantId} claim of a service JWT, or null
     * @param headerTenant  {@code X-Tenant-Id} header value, or null
     * @param defaultTenant organization used when the call names none
     * @return the claim, else the trimmed header, else the default; null when the header is present but malformed
     */
    static String resolve(String tokenTenant, String headerTenant, String defaultTenant) {
        if (tokenTenant != null && !tokenTenant.isBlank()) {
            return tokenTenant.trim();
        }
        if (headerTenant == null || headerTenant.isBlank()) {
            return defaultTenant;
        }
        String trimmed = headerTenant.trim();
        return VALID.matcher(trimmed).matches() ? trimmed : null;
    }
}
