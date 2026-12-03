package com.railcab.searchsync.domain.document;

import java.util.Set;

/**
 * The model codes Rider_SearchAPI knows ({@code SearchModel}). A test compares this list with the SearchAPI source in the
 * monorepo, so a model added there fails the build here until it is added.
 */
public final class SearchModels {

    /** Codes of {@code com.railcab.search.model.SearchModel}. */
    public static final Set<String> KNOWN = Set.of("RIDE", "DRIVER", "VEHICLE", "SUPPORT_TICKET", "REFUND_REQUEST", "USER",
            "ROLE", "TENANT", "GROUP", "APPLICATION", "API_CLIENT", "SECURITY_POLICY", "DOCUMENT",
            "NOTIFICATION_TEMPLATE", "VENDOR", "MATRIMONY_PROFILE", "REPORT", "REPORT_CONFIGURATION", "REPORT_SYSTEM_CONFIG",
            "REPORT_CUSTOM_FIELD", "REPORT_TEMPLATE", "REPORT_AUDIT_LOG", "REPORT_MERCHANT");

    private SearchModels() {
    }

    /** Whether the code is a model SearchAPI knows. */
    public static boolean isKnown(String model) {
        return model != null && KNOWN.contains(model);
    }
}
