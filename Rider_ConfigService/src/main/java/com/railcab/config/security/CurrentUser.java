package com.railcab.config.security;

import com.railcab.config.common.ConfigException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Reads the caller from the security context. The user id is the UAM user id (the token subject), a
 * string, never a number. Whether the caller may use an endpoint at all is decided by the gateway's
 * privilege check, not here. Controllers take the id from here, never from a request body, so one
 * user can not act on another's bookings.
 */
public final class CurrentUser {
    private CurrentUser() {
    }

    /** @throws ConfigException 401 when there is no authenticated caller */
    public static String requireId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || TenantConstants.ANONYMOUS_PRINCIPAL.equals(auth.getName())) {
            throw new ConfigException(TenantConstants.AUTH_REQUIRED_MESSAGE, HttpStatus.UNAUTHORIZED);
        }
        return auth.getName();
    }

}
