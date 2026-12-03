package com.matrimonial.api.service.identity;

import org.springframework.security.core.Authentication;

/** The organization of the signed-in caller's session (the verified token's tenantId), or null when it has none. */
public final class CallerTenant {

    private CallerTenant() {
    }

    public static String of(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        Object details = authentication.getDetails();
        String tenantId = details instanceof CallerSession session ? session.tenantId() : details instanceof String text ? text : null;
        return tenantId != null && !tenantId.isBlank() ? tenantId : null;
    }
}
