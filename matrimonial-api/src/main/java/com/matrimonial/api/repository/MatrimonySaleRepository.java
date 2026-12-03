package com.matrimonial.api.repository;

import com.matrimonial.api.domain.sales.MatrimonySale;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Port for the matrimony sales waiting for, or posted to, the Wallet-only ledger. */
public interface MatrimonySaleRepository {

    /**
     * Stores the sale. A new sale whose event id already exists is refused with a
     * {@link org.springframework.dao.DataIntegrityViolationException} (the event id is unique).
     */
    MatrimonySale save(MatrimonySale sale);

    /** The sale with this event id (event ids are unique across organizations: they contain a payment or profile id). */
    Optional<MatrimonySale> findByEventId(String eventId);

    /**
     * Up to {@code limit} PENDING sales due by {@code now} (no next attempt set, or set at or before it), oldest first. Every
     * organization: each sale is posted with its own organization.
     */
    List<MatrimonySale> findDue(Instant now, int limit);
}
