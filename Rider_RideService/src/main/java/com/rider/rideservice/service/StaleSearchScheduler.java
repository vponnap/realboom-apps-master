package com.rider.rideservice.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the no-driver timeout ({@link NoDriverTimeoutService}): a SEARCHING ride nobody accepted within
 * {@code ride.search.noDriverTimeoutSeconds} (per city, default 240 s) moves to NO_DRIVER and the customer is told.
 * Runs every {@code rider.dispatch.expire-stale-searches-interval-ms} (default 10 s) under a ShedLock, so one instance
 * at a time; the service itself is idempotent per ride.
 */
@Component
@RequiredArgsConstructor
public class StaleSearchScheduler {

    private final NoDriverTimeoutService noDriverTimeoutService;

    @Scheduled(fixedDelayString = "${rider.dispatch.expire-stale-searches-interval-ms:10000}")
    @SchedulerLock(name = "expire-stale-searches", lockAtMostFor = "PT30S", lockAtLeastFor = "PT2S")
    public void run() {
        noDriverTimeoutService.expireDueSearches();
    }
}
