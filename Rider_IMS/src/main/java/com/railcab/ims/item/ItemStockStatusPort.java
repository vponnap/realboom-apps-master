package com.railcab.ims.item;

/**
 * Port the item module depends on to answer ledger-shaped questions about itself — implemented by
 * the ledger module (backed by {@code Movement} / {@code StockBucketBalance}). Item never queries
 * ledger internals directly; this is the seam that keeps the two modules decoupled.
 */
public interface ItemStockStatusPort {

    /** FR-ITM-005: base UOM / tracking mode become immutable once any movement exists for the item. */
    boolean hasAnyMovement(String itemId);

    /**
     * FR-ITM-013 / §6.1: on-hand across every site and entity. Note: "no open demand" (the other
     * half of the discontinue guard) is an OUT-module concept (allocations/orders) not modeled in
     * this phase — only the on-hand check is enforced here.
     */
    boolean isOnHandZero(String itemId);
}
