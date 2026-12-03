package com.railcab.config.security;

import java.util.List;

import io.jsonwebtoken.Claims;

/** Reads the role claims of a token ({@code roles} list or single {@code role}). */
final class TokenRoles {

    private TokenRoles() {
    }

    static List<String> of(Claims claims) {
        Object roles = claims.get(TenantConstants.ROLES_CLAIM);
        if (roles instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        Object role = claims.get(TenantConstants.ROLE_CLAIM);
        return role == null ? List.of() : List.of(String.valueOf(role));
    }

    static boolean isService(Claims claims) {
        return of(claims).stream().anyMatch(r -> TenantConstants.SERVICE_ROLE.equals(r)
                || (TenantConstants.ROLE_PREFIX + TenantConstants.SERVICE_ROLE).equals(r));
    }
}
