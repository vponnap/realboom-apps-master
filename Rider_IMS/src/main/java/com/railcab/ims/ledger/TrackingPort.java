package com.railcab.ims.ledger;

/**
 * Port the ledger depends on to enforce and update lot/serial tracking state — implemented by the
 * traceability module (backed by {@code Lot}/{@code SerialUnit}). Standard dependency inversion:
 * ledger owns the interface because ledger is the consumer, traceability provides the adapter.
 *
 * <p>Scope note: only the two triggers the generic ledger API can unambiguously infer today are
 * wired here — a receipt (SUPPLIER system bucket → a real location) and a scrap (a real location →
 * SCRAP system bucket). Allocation, despatch, transfer, and RMA transitions on
 * {@code SerialUnit}'s state machine are driven directly by the OUT/TRF/RTN modules once they
 * exist, since only they know the business trigger a plain balanced movement can't disambiguate.
 */
public interface TrackingPort {

    record CheckResult(boolean allowed, String reasonIfBlocked) {
        public static CheckResult permit() {
            return new CheckResult(true, null);
        }

        public static CheckResult blocked(String reason) {
            return new CheckResult(false, reason);
        }
    }

    /** BR-043 (recall/hold block) and BR-006 (scrapped-serial-reuse block), checked before posting. */
    CheckResult checkAllowed(String itemId, String lot, String serial);

    /** Auto-provisions the Lot/SerialUnit on first sight; transitions a tracked serial IN_STOCK. */
    void onReceipt(String itemId, String lot, String serial, String destBucketKey, String actorId);

    /** Terminal SCRAPPED transition — the serial (if any) can never be reused (BR-006, FR-TRC-010). */
    void onScrap(String itemId, String lot, String serial, String actorId);

    /** A plain relocation between two non-system buckets: no state-machine transition, just currentBucketKey. */
    void onRelocate(String itemId, String lot, String serial, String destBucketKey);
}
