package com.rider.workflowservice.callback;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Retries end-of-flow callbacks the owner has not confirmed (doubling waits, up to {@code workflow.callbacks.max-attempts}).
 * Runs every {@code workflow.callbacks.interval-ms} (default one minute); the work itself, and the
 * one-instance-at-a-time lease, are in {@link CallbackOutboxService#processDue()}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallbackOutboxJob {

    private final CallbackOutboxService service;

    /** One round of the job. Never throws: a failed round is logged and the next one tries again. */
    @Scheduled(fixedDelayString = "${workflow.callbacks.interval-ms:60000}",
            initialDelayString = "${workflow.callbacks.initial-delay-ms:60000}")
    public void run() {
        try {
            int attempted = service.processDue();
            if (attempted > 0) {
                log.info("workflow.callback.job attempted={}", attempted);
            }
        } catch (RuntimeException e) {
            log.warn("workflow.callback.job-failed reason={}", e.getClass().getSimpleName());
        }
    }
}
