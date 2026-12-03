package com.rider.rideservice.service;

import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.repository.SosAlertRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Escalates SOS alerts that remain in NEW status for longer than the configured
 * threshold. Ported from the monolith's SosEscalationScheduler, minus the email
 * integration (spring-boot-starter-mail is out of scope for this microservice).
 * Escalation now also notifies the configured ops/on-call team via Rider_NMS
 * (rider.sos.escalation-notify-user-ids) — previously this only logged at WARN, which meant
 * an escalated SOS alert was invisible unless someone was actively tailing logs. Notification
 * is best-effort (NmsServiceClient.notify never throws) and never blocks the status flip
 * that's this scheduler's primary job.
 * ShedLock prevents duplicate execution across multiple instances.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SosEscalationScheduler {

    private final SosAlertRepository sosAlertRepository;
    private final RideSettings properties;
    private final NmsServiceClient nmsServiceClient;

    @Scheduled(fixedRateString = "${app.sos.check-interval-ms:120000}")
    @SchedulerLock(name = "sos-escalation", lockAtMostFor = "PT30S", lockAtLeastFor = "PT10S")
    public void escalateUnresolvedAlerts() {
        LocalDateTime threshold = LocalDateTime.now()
                .minusMinutes(properties.sos().escalationThresholdMinutes());
        List<SosAlertEntity> pending = sosAlertRepository.findByStatusAndCreatedAtBefore("NEW", threshold);

        if (pending.isEmpty()) return;

        log.warn("Escalating {} unacknowledged SOS alert(s)", pending.size());
        for (SosAlertEntity alert : pending) {
            alert.setStatus("ESCALATED");
            alert.setEscalatedAt(LocalDateTime.now());
            sosAlertRepository.save(alert);
            log.warn("SOS escalated — alertId={}", alert.getId());
            notifyOpsTeam(alert);
        }
    }

    private void notifyOpsTeam(SosAlertEntity alert) {
        List<String> opsUserIds = properties.sos().escalationNotifyUserIds();
        if (opsUserIds.isEmpty()) {
            log.warn("No rider.sos.escalation-notify-user-ids configured — skipping NMS notification for escalated SOS alert {}",
                    alert.getId());
            return;
        }
        nmsServiceClient.notify(SosNotifications.forEscalation(alert, opsUserIds));
    }
}
