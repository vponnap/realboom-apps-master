package com.railcab.searchsync.domain.document;

import com.railcab.searchsync.domain.job.Ownership;
import java.util.Map;
import java.util.Set;

/**
 * Which ownerships a model may be synced with, derived from how Rider_SearchAPI scopes search results
 * ({@code TenantScopingProperties}): a model whose results are filtered by organization must be synced with its
 * organization id, otherwise its documents would be written without the field the filter relies on.
 */
public final class ModelOwnershipRules {

    private static final Set<Ownership> ORGANIZATION = Set.of(Ownership.TENANT, Ownership.TENANT_OR_SHARED);
    private static final Set<Ownership> SHARED_ALLOWED = Set.of(Ownership.TENANT_OR_SHARED);

    /** Models that are organization data (OWN) in SearchAPI, or are indexed with the organization by their service. */
    private static final Map<String, Set<Ownership>> ALLOWED = Map.ofEntries(
            Map.entry("USER", ORGANIZATION),
            Map.entry("API_CLIENT", ORGANIZATION),
            Map.entry("SECURITY_POLICY", ORGANIZATION),
            Map.entry("RIDE", ORGANIZATION),
            Map.entry("DRIVER", ORGANIZATION),
            Map.entry("VEHICLE", ORGANIZATION),
            Map.entry("SUPPORT_TICKET", ORGANIZATION),
            Map.entry("REFUND_REQUEST", ORGANIZATION),
            Map.entry("VENDOR", ORGANIZATION),
            Map.entry("DOCUMENT", ORGANIZATION),
            Map.entry("REPORT", ORGANIZATION),
            Map.entry("REPORT_CONFIGURATION", ORGANIZATION),
            Map.entry("REPORT_SYSTEM_CONFIG", ORGANIZATION),
            Map.entry("REPORT_CUSTOM_FIELD", ORGANIZATION),
            Map.entry("REPORT_TEMPLATE", ORGANIZATION),
            Map.entry("REPORT_AUDIT_LOG", ORGANIZATION),
            Map.entry("REPORT_MERCHANT", ORGANIZATION),
            Map.entry("ROLE", SHARED_ALLOWED),
            Map.entry("NOTIFICATION_TEMPLATE", SHARED_ALLOWED),
            Map.entry("MATRIMONY_PROFILE", Set.of(Ownership.OWNER)),
            Map.entry("TENANT", Set.of(Ownership.SYSTEM)),
            Map.entry("APPLICATION", Set.of(Ownership.SYSTEM)),
            Map.entry("GROUP", Set.of(Ownership.SYSTEM, Ownership.TENANT, Ownership.TENANT_OR_SHARED)));

    private ModelOwnershipRules() {
    }

    /** The ownerships the model may be synced with. */
    public static Set<Ownership> allowedFor(String model) {
        return ALLOWED.getOrDefault(model, Set.of(Ownership.values()));
    }
}
