package com.rider.workflowservice.changerequest;

import java.util.Arrays;
import java.util.Optional;

/** Where a change request is in its life. Stored by name in {@code workflow_change_requests.status}. */
public enum ChangeRequestStatus {
    /** Waiting for a checker. */
    PENDING,
    /** Approved; the owner of the data has not (yet) been told, or not successfully. */
    APPROVED,
    /** A checker rejected it (the comment says why). */
    REJECTED,
    /** The maker took it back before anyone decided. */
    WITHDRAWN,
    /** The owner confirmed it applied the change. */
    APPLIED,
    /** The owner's current value no longer matched {@code before}, so nothing was applied; submit a fresh request. */
    STALE,
    /** Approved, but the owner could not be reached or failed; retried, and stays here once attempts run out. */
    APPLY_FAILED;

    /** The status named by {@code text} (any case), or empty when blank or unknown. */
    public static Optional<ChangeRequestStatus> parse(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(s -> s.name().equalsIgnoreCase(text.trim())).findFirst();
    }
}
