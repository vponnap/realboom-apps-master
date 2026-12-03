package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Per-user, per-event-type delivery channel choice (push/email/sms/none - see
 * DomainEnums.NotificationChannel). Keyed by userId, not profileId, since
 * NotificationService.sendPush is always called with a userId and ops accounts never need
 * one. No row means "everything on PUSH" (see NotificationPreferenceService) - a row is
 * only created the first time a user actually changes a default.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPreference {
    private String id;

    @NotBlank
    private String userId;

    private DomainEnums.NotificationChannel newInterestChannel;
    private DomainEnums.NotificationChannel interestAcceptedChannel;
    private DomainEnums.NotificationChannel newMatchChannel;
    private DomainEnums.NotificationChannel newMessageChannel;

    @NotNull
    private Instant updatedAt;
}
