package com.rider.customerservice.customer.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs {@link WelcomeCreditsService}. This service has no ShedLock: two instances running together is safe because the
 * wallet answers a repeated key with the original journal.
 */
@Component
@EnableScheduling
@RequiredArgsConstructor
public class WelcomeCreditsScheduler {

    private final WelcomeCreditsService welcomeCredits;

    @Scheduled(fixedDelayString = "${rider.welcome-credits.poll-ms:5000}")
    public void run() {
        welcomeCredits.grantPending();
    }
}
