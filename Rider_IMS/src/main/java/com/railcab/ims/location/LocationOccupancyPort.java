package com.railcab.ims.location;

import java.math.BigDecimal;

/**
 * Port the location module depends on to answer "what's physically in this bin right now" —
 * implemented by the ledger module (backed by {@code StockBucketBalance}), since occupancy is a
 * projection of the stock ledger, not something Location itself stores. Standard dependency-
 * inversion: the consumer (location) owns the interface, the producer (ledger) provides the adapter.
 */
public interface LocationOccupancyPort {

    /** FR-LOC-013: a location may only be retired when empty and has no open tasks (tasks: deferred to OUT/RCV). */
    boolean isEmpty(String locationId);

    OccupancySnapshot currentOccupancy(String locationId);

    /**
     * @param occupyingItemId well-defined only when the location's mixing rule has kept it to a single
     *                        item/lot so far; {@code null} when empty.
     */
    record OccupancySnapshot(BigDecimal currentWeight, BigDecimal currentVolume, boolean hasStock,
                              String occupyingItemId, String occupyingLot) {
        public static OccupancySnapshot empty() {
            return new OccupancySnapshot(BigDecimal.ZERO, BigDecimal.ZERO, false, null, null);
        }
    }
}
