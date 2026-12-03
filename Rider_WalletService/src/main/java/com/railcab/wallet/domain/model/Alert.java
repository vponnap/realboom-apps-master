package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Something an administrator should look at.
 *
 * @param id             alert id
 * @param tenantId       organization
 * @param type           what it is about
 * @param dedupeKey      identifies the situation, so the same one is raised once
 * @param appCode        the app it concerns, if any
 * @param subjectRef     the account owner, journal or run it concerns
 * @param amount         the amount involved, if any
 * @param message        a sentence for people (English; screens translate the type)
 * @param status         OPEN until someone acknowledges it
 * @param createdAt      when it was raised
 * @param notifiedAt     when the notification was handed to the notification service
 * @param acknowledgedBy who acknowledged it
 * @param acknowledgedAt when
 */
public record Alert(UUID id, String tenantId, AlertType type, String dedupeKey, String appCode, String subjectRef,
                    Money amount, String message, AlertStatus status, Instant createdAt, Instant notifiedAt,
                    String acknowledgedBy, Instant acknowledgedAt) {
}
