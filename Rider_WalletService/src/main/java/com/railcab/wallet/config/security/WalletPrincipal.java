package com.railcab.wallet.config.security;

import java.util.List;

/**
 * The verified caller, stored as the principal of the Spring Security authentication. Built only from a token signed
 * with the shared secret (or the shared service token), never from a request body.
 *
 * @param userId   token subject, or {@code SERVICE:<name>} for an internal caller
 * @param roles    roles without the {@code ROLE_} prefix
 * @param apps     the token's {@code apps} claim (application codes), null when absent
 * @param tenantId the token's {@code tenantId} claim or the configured default tenant
 * @param service  true for an internal (service) caller
 * @param franchiseIds the token's {@code franchiseIds} claim, empty when absent
 */
public record WalletPrincipal(String userId, List<String> roles, List<String> apps, String tenantId,
                              boolean service, List<String> franchiseIds) {

    /** A principal with no franchises (a service, or a token without the claim). */
    public WalletPrincipal(String userId, List<String> roles, List<String> apps, String tenantId, boolean service) {
        this(userId, roles, apps, tenantId, service, List.of());
    }

    /** @return the user id, so {@code Authentication.getName()} is the user id */
    @Override
    public String toString() {
        return userId;
    }
}
