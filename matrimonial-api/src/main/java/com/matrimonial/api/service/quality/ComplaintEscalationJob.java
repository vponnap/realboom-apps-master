package com.matrimonial.api.service.quality;

import com.matrimonial.api.config.ComplaintProperties;
import com.matrimonial.api.domain.Complaint;
import com.matrimonial.api.domain.ComplaintStatus;
import com.matrimonial.api.repository.ComplaintRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/** Passes complaints the franchise did not act on in time to HQ. Safe on several instances: moving a complaint to HQ twice changes nothing. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.complaints.escalation-enabled", havingValue = "true", matchIfMissing = true)
public class ComplaintEscalationJob {

    private static final Logger log = LoggerFactory.getLogger(ComplaintEscalationJob.class);

    private final ComplaintRepository complaints;
    private final ComplaintProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.complaints.escalation-delay-ms:3600000}", initialDelayString = "${app.complaints.escalation-delay-ms:3600000}")
    public void run() {
        escalateOverdue();
    }

    /** One round; returns how many complaints went to HQ. Exposed for tests. */
    public int escalateOverdue() {
        Instant now = clock.instant();
        int moved = 0;
        for (Complaint complaint : complaints.findFranchiseOverdue(now, Math.max(properties.getEscalationBatchSize(), 1))) {
            try {
                complaint.setStatus(ComplaintStatus.ESCALATED);
                complaint.setEscalatedAt(now);
                complaints.save(complaint);
                moved++;
            } catch (RuntimeException e) {
                log.warn("complaint.escalation.failed complaintId={} reason={}", complaint.getId(), e.getClass().getSimpleName());
            }
        }
        return moved;
    }
}
