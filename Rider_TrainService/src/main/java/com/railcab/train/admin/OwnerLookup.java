package com.railcab.train.admin;

import java.util.Map;

/**
 * Null-safe owner lookup for admin list rows. Rows without a user id (for example a guest booking) are normal, and the
 * directory returns immutable maps ({@code Map.of()}) that throw on a {@code null} key.
 */
public final class OwnerLookup {

    private OwnerLookup() {
    }

    /** The summary for the user id, or {@code null} when the id is null or unknown. */
    public static UserSummary of(Map<String, UserSummary> owners, String userId) {
        return userId == null ? null : owners.get(userId);
    }
}
