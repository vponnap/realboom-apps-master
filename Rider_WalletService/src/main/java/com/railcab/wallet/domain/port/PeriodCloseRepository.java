package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.PeriodClose;
import com.railcab.wallet.domain.model.PeriodSummaryRow;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Closed periods of an organization. */
public interface PeriodCloseRepository {

    /** Stores a close; a second close of the same day is refused by the database. @return true when inserted */
    boolean insert(PeriodClose close);

    /** Closes of the organization, newest first. */
    List<PeriodClose> list(String tenantId, int limit);

    /** The last day of the latest close, if any. */
    Optional<LocalDate> latestPeriodEnd(String tenantId);

    /** What was posted from {@code from} (inclusive) up to {@code to} (exclusive). {@code from} null = from the start. */
    List<PeriodSummaryRow> summarise(String tenantId, Instant from, Instant to);
}
