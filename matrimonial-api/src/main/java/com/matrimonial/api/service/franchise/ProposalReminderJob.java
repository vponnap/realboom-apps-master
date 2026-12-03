package com.matrimonial.api.service.franchise;

import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.service.engagement.ProposalStageNotifier;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Reminds the agents of both customers before a meeting, and tells them when a customer's request has waited longer than the agreed
 * first-response time. Safe on several instances: the proposal is marked first (a proposal changed by another instance in the meantime
 * fails to save and is skipped), then the agents are told, so a reminder is sent at most once. A failed message is not retried.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.franchise-matrimony.reminders-enabled", havingValue = "true", matchIfMissing = true)
public class ProposalReminderJob {

    private static final Logger log = LoggerFactory.getLogger(ProposalReminderJob.class);

    private final FranchiseProposalRepository proposals;
    private final ProposalStageNotifier notifier;
    private final FranchiseMatrimonyProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.franchise-matrimony.reminder-delay-ms:900000}", initialDelayString = "${app.franchise-matrimony.reminder-delay-ms:900000}")
    public void run() {
        remindMeetings();
        flagOverdueRequests();
    }

    /** One round of meeting reminders; returns how many proposals were reminded. Exposed for tests. */
    public int remindMeetings() {
        Instant now = clock.instant();
        Instant until = now.plus(Duration.ofHours(Math.max(properties.getMeetingReminderLeadHours(), 1)));
        int sent = 0;
        for (FranchiseProposal proposal : proposals.findMeetingsDue(now, until, batch())) {
            try {
                proposal.setMeetingReminderSentAt(now);
                proposals.save(proposal);
                notifier.meetingSoon(proposal);
                sent++;
            } catch (RuntimeException e) {
                log.warn("proposal.reminder.failed proposalId={} reason={}", proposal.getId(), e.getClass().getSimpleName());
            }
        }
        return sent;
    }

    /** One round of overdue-request alerts; returns how many proposals were flagged. Exposed for tests. */
    public int flagOverdueRequests() {
        if (properties.getFirstResponseHours() <= 0) {
            return 0;
        }
        Instant now = clock.instant();
        int flagged = 0;
        for (FranchiseProposal proposal : proposals.findFirstResponseOverdue(now, batch())) {
            try {
                proposal.setSlaBreachNotifiedAt(now);
                proposals.save(proposal);
                notifier.firstResponseOverdue(proposal);
                flagged++;
            } catch (RuntimeException e) {
                log.warn("proposal.overdue.failed proposalId={} reason={}", proposal.getId(), e.getClass().getSimpleName());
            }
        }
        return flagged;
    }

    private int batch() {
        return Math.max(properties.getReminderBatchSize(), 1);
    }
}
