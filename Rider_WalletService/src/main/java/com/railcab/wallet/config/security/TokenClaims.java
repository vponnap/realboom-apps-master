package com.railcab.wallet.config.security;

import io.jsonwebtoken.Claims;

import java.util.List;

import static com.railcab.wallet.config.security.SecurityConstants.*;

/** Reads the role, app and tenant claims of a UAM token. */
final class TokenClaims {

    private TokenClaims() {
    }

    /** @return the roles ({@code roles} list or single {@code role}) without the ROLE_ prefix */
    static List<String> roles(Claims claims) {
        Object roles = claims.get(ROLES_CLAIM);
        List<String> raw;
        if (roles instanceof List<?> list) {
            raw = list.stream().map(String::valueOf).toList();
        } else {
            Object role = claims.get(ROLE_CLAIM);
            raw = role == null ? List.of() : List.of(String.valueOf(role));
        }
        return raw.stream().map(r -> r.startsWith(ROLE_PREFIX) ? r.substring(ROLE_PREFIX.length()) : r).distinct()
                .toList();
    }

    /** @return the {@code apps} claim, or null when the token has none */
    static List<String> apps(Claims claims) {
        Object apps = claims.get(APPS_CLAIM);
        return apps instanceof List<?> list ? list.stream().map(String::valueOf).toList() : null;
    }

    /** @return the {@code franchiseIds} claim (the person's active franchises in the session's organization), empty when absent */
    static List<String> franchiseIds(Claims claims) {
        Object ids = claims.get(FRANCHISE_IDS_CLAIM);
        return ids instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
    }

    /** @return the {@code tenantId} claim, or the fallback when absent or blank */
    static String tenant(Claims claims, String fallback) {
        Object tenant = claims.get(TENANT_CLAIM);
        return tenant == null || String.valueOf(tenant).isBlank() ? fallback : String.valueOf(tenant);
    }

    /** @return true for a token minted for a service (role SERVICE) */
    static boolean isService(Claims claims) {
        return roles(claims).contains(SERVICE_ROLE);
    }
}
