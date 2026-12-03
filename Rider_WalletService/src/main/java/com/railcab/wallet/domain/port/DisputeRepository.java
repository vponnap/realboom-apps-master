package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Dispute;
import com.railcab.wallet.domain.model.DisputeOutcome;
import com.railcab.wallet.domain.model.DisputeStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Disputes of an organization. */
public interface DisputeRepository {

    /** Stores a new dispute; a repeat of the same key by the same person is ignored. @return true when inserted */
    boolean insert(Dispute dispute);

    Optional<Dispute> findByKey(String tenantId, String raisedBy, String requestKey);

    Optional<Dispute> findById(String tenantId, UUID id);

    /** Newest first; {@code status} null = all. */
    List<Dispute> list(String tenantId, DisputeStatus status, int limit);

    /**
     * Takes an OPEN dispute for resolution. Only one caller can win. The journal id is added by {@link #attachJournal}.
     * @return true when this call resolved it
     */
    boolean resolve(String tenantId, UUID id, DisputeOutcome outcome, String note, String by, Instant at);

    /** Records the posting a resolution made. */
    void attachJournal(UUID id, UUID journalId);
}
