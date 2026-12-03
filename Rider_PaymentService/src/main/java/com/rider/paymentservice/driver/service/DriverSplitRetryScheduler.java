package com.rider.paymentservice.driver.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Completes driver payment records that were saved before their ride's fare split was available
 * ({@code DriverSplitStatus.PENDING_SPLIT}). One instance at a time (ShedLock); each record is only ever filled from Ride's stored
 * split, so a repeated run changes nothing.
 */
@Component
@RequiredArgsConstructor
public class DriverSplitRetryScheduler {

    private final DriverEarningsService driverEarningsService;

    @Scheduled(fixedDelayString = "${app.driver-split.retry-interval-ms:60000}")
    @SchedulerLock(name = "driver-payment-split-retry", lockAtMostFor = "PT5M", lockAtLeastFor = "PT5S")
    public void run() {
        driverEarningsService.completePendingSplits();
    }
}
