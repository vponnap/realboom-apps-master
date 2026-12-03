package com.railcab.wallet.application;

import java.util.List;

/**
 * The authenticated caller as read from the verified token (never from a request body).
 *
 * @param userId   token subject (UAM user id), or {@code SERVICE:<name>} for an internal caller
 * @param role     primary role without the ROLE_ prefix, or null
 * @param roles    every role without the ROLE_ prefix
 * @param apps     application codes from the token's {@code apps} claim; null when the claim is absent
 * @param tenantId tenant from the token's {@code tenantId} claim, or the configured default
 * @param service  true for an internal (service-token) caller
 * @param franchiseIds the token's {@code franchiseIds} claim (the caller's active franchises), empty when absent
 */
public record CallerIdentity(String userId, String role, List<String> roles, List<String> apps, String tenantId,
                             boolean service, List<String> franchiseIds) {

    /** A caller with no franchises. */
    public CallerIdentity(String userId, String role, List<String> roles, List<String> apps, String tenantId, boolean service) {
        this(userId, role, roles, apps, tenantId, service, List.of());
    }

    /** @return true when the token's franchiseIds claim names this franchise (one of the caller's active franchises) */
    public boolean hasFranchise(String franchiseId) {
        return franchiseIds != null && franchiseId != null && franchiseIds.contains(franchiseId);
    }

    /** @return true when the token's apps claim contains the app */
    public boolean hasApp(String appCode) {
        return apps != null && apps.contains(appCode);
    }
}
