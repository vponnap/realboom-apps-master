package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A real, persisted ops-facing notification feed - distinct from the customer-facing
 * push (NotificationService/NmsNotificationService) and unrelated to it. Created
 * whenever new work lands in an ops queue (a profile enters PENDING_REVIEW, a report
 * is filed, a success story is submitted) so ops staff have a live, actionable feed
 * instead of having to poll each queue separately.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpsNotification {
    private String id;

    @NotNull
    private DomainEnums.OpsNotificationType type;

    @NotBlank
    private String message;

    /**
     * The profile/report/success-story id this notification is about - lets the ops
     * portal deep-link straight to the relevant record.
     */
    @NotBlank
    private String relatedEntityId;

    private boolean read;

    /** The organization whose member caused it; only that organization's staff see it. Null for platform-level items. */
    private String tenantId;

    @NotNull
    private Instant createdAt;
}
