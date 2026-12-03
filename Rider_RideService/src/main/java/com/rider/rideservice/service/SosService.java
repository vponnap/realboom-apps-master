package com.rider.rideservice.service;

import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.client.EmergencyContactClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.dto.EmergencyContact;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.SosAlertRequest;
import com.rider.rideservice.dto.SosAlertResponse;
import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.repository.SosAlertRepository;
import com.railcab.phone.PhoneNumbers;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.shared.exception.RideConflictException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Emergency SOS alerting. Raising an alert persists it and then, best-effort and without ever
 * blocking or failing the request, notifies the configured ops team and the customer's emergency
 * contact through NMS. Unresolved alerts are still escalated later by {@link SosEscalationScheduler}.
 * Exact coordinates and user ids are never logged above DEBUG.
 */
@Service
@Slf4j
public class SosService {

    private final SosAlertRepository sosAlertRepository;
    private final NmsServiceClient nmsServiceClient;
    private final RideSettings properties;
    private final EmergencyContactClient emergencyContactClient;
    private final Executor notificationExecutor;

    @Autowired
    public SosService(SosAlertRepository sosAlertRepository, NmsServiceClient nmsServiceClient,
                      RideSettings properties, EmergencyContactClient emergencyContactClient) {
        this(sosAlertRepository, nmsServiceClient, properties, emergencyContactClient,
                Executors.newVirtualThreadPerTaskExecutor());
    }

    /** Test seam: lets a test run the contact notification inline. */
    SosService(SosAlertRepository sosAlertRepository, NmsServiceClient nmsServiceClient,
               RideSettings properties, EmergencyContactClient emergencyContactClient,
               Executor notificationExecutor) {
        this.sosAlertRepository = sosAlertRepository;
        this.nmsServiceClient = nmsServiceClient;
        this.properties = properties;
        this.emergencyContactClient = emergencyContactClient;
        this.notificationExecutor = notificationExecutor;
    }

    /**
     * Persists the alert in NEW status, then notifies ops immediately and the customer's emergency
     * contact asynchronously (looked up with the service token, so no caller token is needed).
     */
    public SosAlertResponse createAlert(SosAlertRequest req) {
        SosAlertEntity alert = SosAlertEntity.builder()
                .id(UUID.randomUUID().toString())
                .rideId(req.rideId())
                .userId(req.userId())
                .userType(req.userType())
                .lat(req.lat())
                .lng(req.lng())
                .message(req.message())
                .tenantId(TenantAccess.stamp())
                .createdAt(LocalDateTime.now())
                .build();

        sosAlertRepository.save(alert);

        log.warn("SOS alert raised alertId={}", alert.getId());
        log.debug("SOS alert detail alertId={} rideId={} userId={} userType={}",
                alert.getId(), req.rideId(), req.userId(), req.userType());

        notifyOps(alert);
        notifyEmergencyContact(alert);

        return new SosAlertResponse(
                alert.getId(),
                alert.getRideId(),
                alert.getStatus(),
                "SOS received. Our support team will contact you shortly."
        );
    }

    /** Every SOS alert ever raised, most-recent-first — support/ops dashboard view. */
    public List<SosAlertEntity> listAll() {
        return sosAlertRepository.findAllByOrderByCreatedAtDesc();
    }

    /**
     * Operator list of alerts, newest first.
     *
     * @param status   optional status filter (case-insensitive)
     * @param userType optional CUSTOMER or DRIVER filter (case-insensitive)
     * @param page     zero-based page
     * @param size     page size, capped at {@link SosConstants#MAX_PAGE_SIZE}
     * @return the page
     */
    public Page<SosAlertEntity> search(String status, String userType, int page, int size) {
        int safeSize = Math.min(SosConstants.MAX_PAGE_SIZE, Math.max(1, size));
        return sosAlertRepository.search(upperOrNull(status), upperOrNull(userType),
                PageRequest.of(Math.max(0, page), safeSize));
    }

    /**
     * One alert.
     *
     * @param id alert id
     * @return the alert
     * @throws NotFoundException when unknown
     */
    public SosAlertEntity get(String id) {
        return sosAlertRepository.findById(id).orElseThrow(() -> new NotFoundException("SOS alert not found"));
    }

    /**
     * Moves an alert to ACKNOWLEDGED or RESOLVED and records who did it.
     *
     * @param id       alert id
     * @param newStatus ACKNOWLEDGED or RESOLVED
     * @param note     optional note
     * @param actor    UAM id of the operator, taken from the token
     * @return the updated alert
     * @throws NotFoundException     when unknown
     * @throws RideConflictException when the target is not allowed or the move is not valid from the current status
     */
    public SosAlertEntity updateStatus(String id, String newStatus, String note, String actor) {
        String target = upperOrNull(newStatus);
        if (target == null || !SosConstants.OPERATOR_TARGETS.contains(target)) {
            throw new RideConflictException("Status must be ACKNOWLEDGED or RESOLVED");
        }
        SosAlertEntity alert = get(id);
        if (!SosConstants.ALLOWED_SOURCES.get(target).contains(alert.getStatus())) {
            throw new RideConflictException("An alert that is " + alert.getStatus() + " cannot be moved to " + target);
        }
        alert.setStatus(target);
        alert.setHandledBy(actor);
        alert.setHandledAt(LocalDateTime.now());
        alert.setResolutionNote(note == null || note.isBlank() ? null : note.trim());
        log.info("SOS alert {} moved to {}", alert.getId(), target);
        return sosAlertRepository.save(alert);
    }

    private static String upperOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private void notifyOps(SosAlertEntity alert) {
        try {
            List<String> opsUserIds = properties.sos().escalationNotifyUserIds();
            if (opsUserIds.isEmpty()) {
                log.warn("No rider.sos.escalation-notify-user-ids configured, ops not notified of SOS alert {}", alert.getId());
                return;
            }
            nmsServiceClient.notify(SosNotifications.forOps(alert, opsUserIds));
        } catch (Exception e) {
            log.warn("Could not notify ops of SOS alert {}: {}", alert.getId(), e.getClass().getSimpleName());
        }
    }

    private void notifyEmergencyContact(SosAlertEntity alert) {
        if (!Boolean.TRUE.equals(properties.sos().notifyContactsOnCreate())
                || !SosConstants.USER_TYPE_CUSTOMER.equalsIgnoreCase(alert.getUserType())
                || alert.getUserId() == null) {
            return;
        }
        try {
            notificationExecutor.execute(() -> sendToContact(alert));
        } catch (Exception e) {
            log.warn("Could not schedule emergency-contact notification for SOS alert {}: {}",
                    alert.getId(), e.getClass().getSimpleName());
        }
    }

    private void sendToContact(SosAlertEntity alert) {
        try {
            emergencyContactClient.findEmergencyContact(alert.getUserId())
                    .ifPresentOrElse(
                            contact -> PhoneNumbers.toE164(contact.phone()).ifPresentOrElse(
                                    phone -> nmsServiceClient.notify(SosNotifications.forContact(
                                            alert, new EmergencyContact(contact.name(), phone))),
                                    () -> log.warn("Emergency contact phone for SOS alert {} is not a valid phone "
                                            + "number; contact not alerted", alert.getId())),
                            () -> log.info("No emergency contact available for SOS alert {}", alert.getId()));
        } catch (Exception e) {
            log.warn("Could not notify emergency contact for SOS alert {}: {}",
                    alert.getId(), e.getClass().getSimpleName());
        }
    }
}
