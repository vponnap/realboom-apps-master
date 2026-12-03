package com.railcab.franchise.domain.wallet;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Port to the agent wallet allocations waiting to be credited (an outbox): a credit is recorded in the same transaction that
 * makes the person an agent, so it is never lost, and delivered to the wallet afterwards. One allocation per membership.
 */
public interface AgentWalletAllocationStore {

    /** One agent's share of a franchise's wallet allocation. */
    record Allocation(String id, String tenantId, String franchiseId, String memberId, String agentUserId, String applicationCode,
                      BigDecimal amount, String currency, int attempts) {
    }

    /** Records the allocation; a second one for the same membership is ignored. */
    void record(Allocation allocation, Instant now);

    /**
     * Claims up to {@code max} pending allocations that are due, for {@code lease}, across instances: another instance cannot
     * claim them until the lease runs out.
     */
    List<Allocation> claimDue(int max, Instant now, Duration lease);

    /** The wallet credited it. */
    void markCredited(String tenantId, String id, Instant now);

    /** The wallet could not be reached or refused it for now: tried again at {@code nextAttemptAt}. */
    void retryLater(String tenantId, String id, int attempts, Instant nextAttemptAt, String error);
}
