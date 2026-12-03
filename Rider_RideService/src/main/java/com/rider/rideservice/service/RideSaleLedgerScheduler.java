package com.rider.rideservice.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Books finished rides' sales to the commission ledger in the background; one instance at a time (ShedLock). */
@Component
@RequiredArgsConstructor
public class RideSaleLedgerScheduler {

    private final RideSaleLedgerService sales;

    @Scheduled(fixedDelayString = "${rider.sales-ledger.poll-ms:60000}")
    @SchedulerLock(name = "ride-sale-ledger", lockAtMostFor = "PT5M", lockAtLeastFor = "PT1S")
    public void run() {
        sales.postDueSales();
    }
}
