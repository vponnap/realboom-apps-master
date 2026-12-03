package com.railcab.franchise.domain.reconciliation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Port to Rider_WalletService's SALE journals, read back for the nightly reconciliation (internal {@code /sales/lookups}). Wallet
 * being unreachable surfaces as an exception, never as an empty answer.
 */
public interface WalletSaleJournals {

    /** One share of a booked sale; {@code userId} is null for a share booked to a role. */
    record Share(String party, String userId, BigDecimal amount) {
    }

    /** One SALE journal: its request type, POSTED or REVERSED, gross and shares. */
    record Sale(String eventId, String requestType, String status, BigDecimal gross, List<Share> shares) {
        public Sale {
            shares = shares == null ? List.of() : List.copyOf(shares);
        }
    }

    /** The SALE journals of these event ids (at most {@link ReconciliationConstants#LOOKUP_BATCH}); unbooked ones are absent. */
    List<Sale> byEventIds(String tenantId, List<String> eventIds);

    /** One page of the SALE journals posted in [from, to), oldest first; a page shorter than {@code size} is the last. */
    List<Sale> postedBetween(String tenantId, Instant from, Instant to, int page, int size);
}
