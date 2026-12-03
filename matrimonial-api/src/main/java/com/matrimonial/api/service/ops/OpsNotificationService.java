package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.OpsNotification;
import com.matrimonial.api.dto.OpsNotificationResponse;
import com.matrimonial.api.exception.OpsNotificationNotFoundException;
import com.matrimonial.api.repository.OpsNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * A real, persisted ops-facing notification feed - separate from and unrelated to the
 * customer-facing push system (NotificationService/NmsNotificationService). Other
 * services (ProfileService, ReportService, SuccessStoryService) call notify(...)
 * directly whenever new work lands in an ops queue, the same cross-service-call
 * pattern already used for customer push triggers.
 *
 * Live delivery is a broadcast on /topic/ops-notifications, not a per-user
 * convertAndSendToUser - unlike customer notifications (aimed at one specific
 * person), any connected ops staff member should see a new item land in the
 * queue, so every subscriber gets the same message. REST (list/unread-count)
 * stays the source of truth and catch-up path for a client that wasn't
 * connected when a notification fired.
 */
@Service
@RequiredArgsConstructor
public class OpsNotificationService {

    private final OpsNotificationRepository opsNotificationRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final org.springframework.messaging.simp.user.SimpUserRegistry userRegistry;
    private final com.matrimonial.api.repository.UserRepository userRepository;

    public void notify(DomainEnums.OpsNotificationType type, String message, String relatedEntityId) {
        OpsNotification saved = opsNotificationRepository.save(OpsNotification.builder()
                .type(type)
                .message(message)
                .relatedEntityId(relatedEntityId)
                .read(false)
                .tenantId(organizationVisibility.restrictedTenant().filter(t -> !t.isBlank()).orElse(null))
                .createdAt(Instant.now())
                .build());

        pushToStaffOf(saved);
    }

    /**
     * Live delivery goes to each connected ops staff member of the notification's organization, as a private message, never a
     * broadcast: a broadcast topic reaches every connected account of every organization (customers included).
     */
    private void pushToStaffOf(OpsNotification saved) {
        OpsNotificationResponse payload = toResponse(saved);
        String organization = saved.getTenantId() == null ? "" : saved.getTenantId();
        for (org.springframework.messaging.simp.user.SimpUser connected : userRegistry.getUsers()) {
            String userId = connected.getName();
            boolean sameOrganization = organization.equals(java.util.Objects.toString(organizationVisibility.tenantOf(userId), "").trim());
            boolean staff = userRepository.findById(userId).map(user -> user.getRoles() != null && user.getRoles().contains(DomainEnums.Role.OPS)).orElse(false);
            if (sameOrganization && staff) {
                messagingTemplate.convertAndSendToUser(userId, "/queue/ops-notifications", payload);
            }
        }
    }

    public Page<OpsNotificationResponse> list(boolean unreadOnly, Pageable pageable) {
        Page<OpsNotification> page = unreadOnly
                ? opsNotificationRepository.findByRead(false, pageable)
                : opsNotificationRepository.findAll(pageable);
        // Only the caller's own organization's notifications.
        return organizationVisibility.keepVisible(page, pageable, n -> organizationVisibility.callerCanSeeTenant(n.getTenantId()))
                .map(this::toResponse);
    }

    public long unreadCount() {
        return opsNotificationRepository.findByRead(false).stream()
                .filter(n -> organizationVisibility.callerCanSeeTenant(n.getTenantId())).count();
    }

    public void markRead(String id) {
        OpsNotification notification = opsNotificationRepository.findById(id)
                .filter(n -> organizationVisibility.callerCanSeeTenant(n.getTenantId()))
                .orElseThrow(OpsNotificationNotFoundException::new);
        if (notification.isRead()) {
            return;
        }
        notification.setRead(true);
        opsNotificationRepository.save(notification);
    }

    private OpsNotificationResponse toResponse(OpsNotification notification) {
        return OpsNotificationResponse.builder()
                .id(notification.getId())
                .type(notification.getType())
                .message(notification.getMessage())
                .relatedEntityId(notification.getRelatedEntityId())
                .read(notification.isRead())
                .createdAt(notification.getCreatedAt())
                .build();
    }
}
