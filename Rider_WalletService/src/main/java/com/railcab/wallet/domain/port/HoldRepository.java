package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Hold;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Holds. */
public interface HoldRepository {

    void insert(Hold hold);

    void update(Hold hold);

    Optional<Hold> findById(UUID id);

    /** @return the hold opened or closed by this journal, if any */
    Optional<Hold> findByJournal(UUID journalId);

    /** @return ids of OPEN holds that expired before {@code now}, oldest first, at most {@code limit} */
    List<UUID> findExpiredOpen(Instant now, int limit);
}
