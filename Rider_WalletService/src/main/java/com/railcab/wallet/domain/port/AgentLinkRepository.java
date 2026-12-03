package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.AgentLink;

import java.util.Optional;
import java.util.UUID;

/** Agent to customer links. */
public interface AgentLinkRepository {

    /** @return the ACTIVE link of a customer, if any */
    Optional<AgentLink> findActive(String tenantId, String customerUserId);

    /**
     * Inserts an ACTIVE link unless the customer already has one (decided by the partial unique index, so two
     * concurrent callers can not both win). Never fails the surrounding transaction.
     *
     * @return true when this link was inserted
     */
    boolean insertIfNoActive(AgentLink link);

    Optional<AgentLink> findById(UUID id);

    /** Writes status, end time and ended-by. */
    void update(AgentLink link);
}
