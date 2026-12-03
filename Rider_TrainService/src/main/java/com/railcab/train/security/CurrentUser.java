package com.railcab.train.security;

import com.railcab.train.common.TrainException;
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

    /** @throws TrainException 401 when there is no authenticated caller */
    public static String requireId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || SecurityConstants.ANONYMOUS_USER.equals(auth.getName())) {
            throw new TrainException(SecurityConstants.UNAUTHENTICATED_MESSAGE, HttpStatus.UNAUTHORIZED);
        }
        return auth.getName();
    }

}
