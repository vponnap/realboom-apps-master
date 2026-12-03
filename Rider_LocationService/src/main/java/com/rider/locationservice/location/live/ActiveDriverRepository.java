package com.rider.locationservice.location.live;

import java.util.List;

/**
 * Read port over the driver heartbeat index: which drivers pinged recently. Separate from
 * {@code DriverHeartbeatRepository} (write/sweep side) so the live-fleet read path stays independent.
 */
public interface ActiveDriverRepository {

    /**
     * Driver ids whose last ping is at or after {@code sinceMs}, most recent first. Ties are ordered
     * deterministically by id, so paging is stable while the set does not change.
     *
     * @param offset zero-based index of the first row to return
     * @param limit  maximum number of rows
     */
    List<String> findActiveSince(long sinceMs, long offset, int limit);

    /** Number of drivers whose last ping is at or after {@code sinceMs}. */
    long countActiveSince(long sinceMs);
}
