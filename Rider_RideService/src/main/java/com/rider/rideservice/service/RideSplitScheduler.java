package com.rider.rideservice.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Fills in the fare split of finished rides in the background; one instance at a time (ShedLock). */
@Component
@RequiredArgsConstructor
public class RideSplitScheduler {

    private final RideSplitService splits;

    @Scheduled(fixedDelayString = "${rider.split.poll-ms:30000}")
    @SchedulerLock(name = "ride-fare-split", lockAtMostFor = "PT2M", lockAtLeastFor = "PT1S")
    public void run() {
        splits.fillMissing();
    }
}
