package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A staff member's request to hand cash they collected over to the organization.
 *
 * @param id              request id
 * @param tenantId        organization
 * @param collectorUserId who holds the cash
 * @param amount          how much they want to hand over
 * @param note            their note
 * @param status          where it stands
 * @param requestKey      the idempotency key of the request, so a repeat is the same request
 * @param requestedAt     when it was asked
 * @param decidedBy       the administrator who confirmed or rejected it
 * @param decidedAt       when
 * @param decisionNote    the administrator's note or reason
 * @param appCode         the app the confirmed settlement was recorded against
 * @param journalId       the OFFLINE_SETTLEMENT posting of a confirmed request
 */
public record CashHandover(UUID id, String tenantId, String collectorUserId, Money amount, String note,
                           CashHandoverStatus status, String requestKey, Instant requestedAt, String decidedBy,
                           Instant decidedAt, String decisionNote, String appCode, UUID journalId) {
}
