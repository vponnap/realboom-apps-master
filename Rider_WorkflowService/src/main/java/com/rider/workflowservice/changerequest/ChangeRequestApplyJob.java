package com.rider.workflowservice.changerequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The background job of the change request feature: retries approved changes the owner has not confirmed (with
 * exponential backoff, up to {@code workflow.change-requests.apply-max-attempts}) and catches up reviews decided
 * outside the change request API. Runs every {@code workflow.change-requests.apply-interval-ms} (default one minute);
 * the work itself, and the one-instance-at-a-time lease, are in {@link ChangeRequestService#processDue()}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChangeRequestApplyJob {

    private final ChangeRequestService service;

    /** One round of the job. Never throws: a failed round is logged and the next one tries again. */
    @Scheduled(fixedDelayString = "${workflow.change-requests.apply-interval-ms:60000}",
            initialDelayString = "${workflow.change-requests.apply-initial-delay-ms:60000}")
    public void run() {
        try {
            int attempted = service.processDue();
            if (attempted > 0) {
                log.info("workflow.changerequest.job attempted={}", attempted);
            }
        } catch (RuntimeException e) {
            log.warn("workflow.changerequest.job-failed reason={}", e.getClass().getSimpleName());
        }
    }
}
