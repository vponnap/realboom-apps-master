package com.rider.rideservice.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Decides early-drop requests the customer did not answer in time ({@link EarlyDropService#applyTimeouts()}) and places
 * the automated confirmation call of requests still unanswered after {@code ride.earlyDrop.voiceCallAfterSeconds}
 * ({@link EarlyDropVoiceCallService#callDue()}). Both run every few seconds under their own ShedLock (one instance at a
 * time), and each decision or call is claimed once anyway.
 */
@Component
@RequiredArgsConstructor
public class EarlyDropTimeoutScheduler {

    private final EarlyDropService earlyDropService;
    private final EarlyDropVoiceCallService voiceCallService;

    @Scheduled(fixedDelayString = "${rider.early-drop.timeout-sweep-interval-ms:5000}")
    @SchedulerLock(name = "early-drop-timeouts", lockAtMostFor = "PT30S", lockAtLeastFor = "PT2S")
    public void run() {
        earlyDropService.applyTimeouts();
    }

    @Scheduled(fixedDelayString = "${rider.early-drop.voice-call-sweep-interval-ms:5000}")
    @SchedulerLock(name = "early-drop-voice-calls", lockAtMostFor = "PT30S", lockAtLeastFor = "PT2S")
    public void placeConfirmationCalls() {
        voiceCallService.callDue();
    }
}
