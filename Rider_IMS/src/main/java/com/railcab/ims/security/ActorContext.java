package com.railcab.ims.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Resolves the authenticated caller's identity off the validated JWT (ASM-07 — IMS never holds a
 * user store, the corporate IdP is the sole source of identity). Used to stamp {@code actor_id} on
 * every ledger movement and audit event (§4.4, FR-SEC-006).
 */
@Component
public class ActorContext {

    /** @return the caller's stable subject id, or {@code "system"} for unauthenticated/batch contexts. */
    public String currentActorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return "system";
        }
        return jwt.getSubject();
    }
}
