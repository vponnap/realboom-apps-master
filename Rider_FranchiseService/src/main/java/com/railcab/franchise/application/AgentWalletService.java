package com.railcab.franchise.application;

import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.domain.wallet.AgentWalletAllocationStore;
import com.railcab.franchise.domain.wallet.AgentWalletAllocationStore.Allocation;
import com.railcab.franchise.domain.wallet.AgentWalletPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A franchise's agent wallet allocation: the franchise is given a multiple of its fee for an application (twice by default),
 * shared equally between that application's agent places, and each person who becomes an agent gets one share in their
 * central wallet. The share is recorded in the transaction that makes them an agent (so it is never lost) and credited by
 * Rider_WalletService afterwards, retried until the wallet takes it. The franchise's own signed terms decide the amount.
 */
public class AgentWalletService {

    private static final Logger log = LoggerFactory.getLogger(AgentWalletService.class);

    /** Longest wait between two delivery attempts of one allocation. */
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);

    private final AgentWalletAllocationStore store;
    private final WalletPosting wallet;
    private final AgentWalletPolicy policy;
    private final Clock clock;

    public AgentWalletService(AgentWalletAllocationStore store, WalletPosting wallet, AgentWalletPolicy policy, Clock clock) {
        this.store = store;
        this.wallet = wallet;
        this.policy = policy;
        this.clock = clock;
    }

    public AgentWalletPolicy policy() {
        return policy;
    }

    /**
     * Records the new agent's share. Call it inside the transaction that confirms the membership. Nothing is recorded when the
     * share is zero (no fee, no places, or the allocation switched off).
     *
     * @return the share recorded, zero when none
     */
    public BigDecimal recordShare(String tenantId, String franchiseId, ApplicationView terms, String memberId, String agentUserId) {
        BigDecimal share = policy.perAgent(terms.fee(), terms.agentLimit());
        if (share.signum() <= 0) {
            return share;
        }
        store.record(new Allocation(UUID.randomUUID().toString(), tenantId, franchiseId, memberId, agentUserId, terms.applicationCode(),
                share, terms.currency(), 0), clock.instant());
        return share;
    }

    /**
     * Credits the pending allocations that are due. A failure (the wallet down, the app not enabled there yet) leaves the
     * allocation pending and tries it again later with a growing wait; nothing is ever credited twice, because the wallet takes
     * one credit per membership.
     *
     * @return how many were credited in this run
     */
    public int deliverDue(int batchSize, Duration lease) {
        Instant now = clock.instant();
        List<Allocation> due = store.claimDue(batchSize, now, lease);
        int credited = 0;
        for (Allocation a : due) {
            try {
                wallet.creditAgentAllocation(a.tenantId(), a.applicationCode(), a.franchiseId(), a.memberId(), a.agentUserId(), a.amount(), a.currency());
                store.markCredited(a.tenantId(), a.id(), clock.instant());
                credited++;
            } catch (RuntimeException e) {
                int attempts = a.attempts() + 1;
                store.retryLater(a.tenantId(), a.id(), attempts, clock.instant().plus(backoff(attempts)), e.getMessage());
                log.warn("franchise.agent-wallet.retry memberId={} attempts={} reason={}", a.memberId(), attempts, e.getMessage());
            }
        }
        return credited;
    }

    /** One minute after the first failure, doubling each time, at most an hour. */
    static Duration backoff(int attempts) {
        int doublings = Math.min(Math.max(attempts - 1, 0), 6);
        Duration wait = Duration.ofMinutes(1L << doublings);
        return wait.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : wait;
    }
}
