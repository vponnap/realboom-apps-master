package com.matrimonial.api.service.franchise;

import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * Tries again to book confirmed marriages whose success fee could not be booked (the franchise service was down, or had no
 * commission plan yet). Safe on several instances: the ledger ignores an event it already has, and a proposal changed by another
 * instance in the meantime is skipped and picked up next round.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.franchise-matrimony.retry-enabled", havingValue = "true", matchIfMissing = true)
public class FranchiseCommissionRetryJob {

    private static final Logger log = LoggerFactory.getLogger(FranchiseCommissionRetryJob.class);

    private final FranchiseProposalRepository proposals;
    private final FranchiseCommissionService commission;
    private final FranchiseMatrimonyProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.franchise-matrimony.retry-delay-ms:300000}", initialDelayString = "${app.franchise-matrimony.retry-delay-ms:300000}")
    public void retryPending() {
        retryRound();
    }

    /** One round; returns how many proposals were booked. Exposed for tests. */
    public int retryRound() {
        int booked = 0;
        for (FranchiseProposal proposal : proposals.findByCommissionStatus(CommissionStatus.PENDING, Math.max(properties.getRetryBatchSize(), 1))) {
            try {
                commission.book(proposal);
                if (proposal.getCommissionStatus() != CommissionStatus.PENDING) {
                    proposal.setUpdatedAt(clock.instant());
                    proposals.save(proposal);
                    booked++;
                }
            } catch (RuntimeException e) {
                // One proposal's failure (for example changed by another instance) must not stop the round.
                log.warn("franchise.commission.retry.failed proposalId={} reason={}", proposal.getId(), e.getClass().getSimpleName());
            }
        }
        return booked;
    }
}
