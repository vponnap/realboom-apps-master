package com.rider.rideservice.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs {@link RideWalletSettlementService} on one instance at a time. A fixed rate, because fixed-delay jobs share one
 * scheduler thread, so a slow settlement run would hold up every other fixed-delay job of this instance, the outbox
 * drain included; the lock stops the ticks from overlapping. A run stops starting new rides after
 * {@code rider.wallet.settlement-run-budget} (90 s), well inside {@code lockAtMostFor}, so a lock never expires under a
 * run that is still going.
 */
@Component
@RequiredArgsConstructor
public class RideWalletSettlementScheduler {

    private final RideWalletSettlementService settlement;

    @Scheduled(fixedRateString = "${rider.wallet.settlement-poll-ms:5000}")
    @SchedulerLock(name = "wallet-ride-settlement", lockAtMostFor = "PT2M", lockAtLeastFor = "PT1S")
    public void run() {
        settlement.settlePendingRides();
    }
}
