package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.CashHandover;
import com.railcab.wallet.domain.model.CashHandoverStatus;
import com.railcab.wallet.domain.model.Money;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Cash handover requests. */
public interface CashHandoverRepository {

    /** Stores a new request; a repeat of the same key for the same person is ignored. @return true when inserted */
    boolean insert(CashHandover handover);

    Optional<CashHandover> findByKey(String tenantId, String collectorUserId, String requestKey);

    Optional<CashHandover> findById(String tenantId, UUID id);

    /** A person's own requests, newest first, at most {@code limit}. */
    List<CashHandover> listByCollector(String tenantId, String collectorUserId, int limit);

    /** An organization's requests in a status, newest first, at most {@code limit}. */
    List<CashHandover> listByStatus(String tenantId, CashHandoverStatus status, int limit);

    /** The total a person has asked to hand over that is still waiting. */
    Money pendingTotal(String tenantId, String collectorUserId);

    /**
     * Moves a PENDING request to a decided status. Only a request that is still PENDING changes, so two people deciding
     * at once cannot both win. @return true when this call decided it
     */
    boolean decide(UUID id, CashHandoverStatus status, String decidedBy, Instant decidedAt, String decisionNote,
                   String appCode, UUID journalId);
}
