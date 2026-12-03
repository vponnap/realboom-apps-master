package com.railcab.searchsync.domain.index;

import java.util.List;

/**
 * The per-item result of one bulk request.
 *
 * @param failures the items that failed (empty when all succeeded)
 */
public record BulkOutcome(List<ItemFailure> failures) {

    public BulkOutcome {
        failures = failures == null ? List.of() : List.copyOf(failures);
    }

    /** A request in which every item succeeded. */
    public static BulkOutcome success() {
        return new BulkOutcome(List.of());
    }

    /**
     * One failed item.
     *
     * @param id     document id
     * @param status HTTP status of the item
     * @param type   Elasticsearch error type
     * @param reason error reason
     */
    public record ItemFailure(String id, int status, String type, String reason) {
    }
}
