package com.rider.rideservice.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends WAITING_CHARGE_STARTED for rides whose free waiting minutes are over ({@link WaitingChargeNoticeService}).
 * ShedLock keeps it to one instance at a time; each notice is claimed once anyway.
 */
@Component
@RequiredArgsConstructor
public class WaitingChargeScheduler {

    private final WaitingChargeNoticeService waitingChargeNoticeService;

    @Scheduled(fixedDelayString = "${rider.waiting.notice-sweep-interval-ms:10000}")
    @SchedulerLock(name = "waiting-charge-notices", lockAtMostFor = "PT30S", lockAtLeastFor = "PT2S")
    public void run() {
        waitingChargeNoticeService.notifyDue();
    }
}
