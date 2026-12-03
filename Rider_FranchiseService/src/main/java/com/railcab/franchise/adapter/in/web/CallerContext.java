package com.railcab.franchise.adapter.in.web;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;

/**
 * Who is calling and for which organization. Both always come from the verified token: the organization is its
 * {@code tenantId} claim, the person is its subject. Nothing is taken from the request body, and a caller whose token
 * names no organization is refused (there is no fallback to a default organization).
 */
public final class CallerContext {

    private CallerContext() {
    }

    /** The organization of the session.
     *
     * @throws FranchiseException (INVALID) when the token names none */
    public static String tenant() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getDetails() instanceof CallerDetails details && details.tenantId() != null && !details.tenantId().isBlank()) {
            return details.tenantId();
        }
        throw FranchiseException.invalid(WebConstants.NO_ORGANIZATION);
    }

    /** The signed-in user's id (the token subject), or null when nobody is signed in. */
    public static String userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }
}
