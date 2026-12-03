package com.rider.rideservice.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Records confirmed direct collections in Rider_PaymentService in the background; one instance at a time (ShedLock). */
@Component
@RequiredArgsConstructor
public class DirectCollectionScheduler {

    private final DirectCollectionRecorder recorder;

    @Scheduled(fixedDelayString = "${rider.direct-collection.poll-ms:30000}")
    @SchedulerLock(name = "ride-direct-collection-record", lockAtMostFor = "PT5M", lockAtLeastFor = "PT1S")
    public void run() {
        recorder.recordDue();
    }
}
