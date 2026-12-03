package com.matrimonial.api.repository;

import com.matrimonial.api.domain.sales.MatrimonySaleReversal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Port for the reversals of refunded matrimony sales waiting for, or posted to, the Wallet-only ledger. */
public interface MatrimonySaleReversalRepository {

    /**
     * Stores the reversal and returns it as stored (with its new version). A new reversal whose event id already exists is refused
     * with a {@link org.springframework.dao.DataIntegrityViolationException} (the event id is unique).
     */
    MatrimonySaleReversal save(MatrimonySaleReversal reversal);

    /** The reversal with this event id (event ids contain the refund id, so they are unique across organizations). */
    Optional<MatrimonySaleReversal> findByEventId(String eventId);

    /** Every reversal of one sale (a sale has at most a handful: one per refund of its payment). */
    List<MatrimonySaleReversal> findBySaleEventId(String saleEventId);

    /** Up to {@code limit} PENDING reversals due by {@code now}, oldest first; every organization (each is posted with its own). */
    List<MatrimonySaleReversal> findDue(Instant now, int limit);
}
