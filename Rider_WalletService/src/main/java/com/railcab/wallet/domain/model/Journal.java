package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One business transaction (design section 5.3), made of two or more balanced entries. Immutable once posted
 * except for the move from POSTED to REVERSED.
 *
 * @param id                  journal id
 * @param tenantId            tenant
 * @param type                journal type
 * @param idempotencyScope    who the key belongs to (the initiating user, {@code SERVICE} or {@code SYSTEM})
 * @param idempotencyKey      the caller's Idempotency-Key
 * @param requestHash         SHA-256 of the canonical request
 * @param appCode             app the action happened in
 * @param initiatedByUserId   initiating user id, {@code SERVICE:<name>} or {@code SYSTEM}
 * @param initiatedByRole     primary role of the initiator
 * @param subjectUserId       customer or agent whose wallet is affected
 * @param referenceType       caller reference type, e.g. {@code RIDE}
 * @param referenceId         caller reference id
 * @param status              POSTED or REVERSED
 * @param reversalOfJournalId journal reversed by this REVERSAL
 * @param relatedJournalId    original journal of a REFUND, triggering journal of an AGENT_COMMISSION
 * @param correlationId       request correlation id
 * @param description         free text shown to users
 * @param metadata            non-secret details (commission rule snapshot, admin reason, before/after)
 * @param totalAmount         sum of the debit entries (= sum of the credit entries)
 * @param postedAt            posting time
 */
public record Journal(UUID id, String tenantId, JournalType type, String idempotencyScope, String idempotencyKey,
                      String requestHash, String appCode, String initiatedByUserId, String initiatedByRole,
                      String subjectUserId, String referenceType, String referenceId, JournalStatus status,
                      UUID reversalOfJournalId, UUID relatedJournalId, String correlationId, String description,
                      Map<String, Object> metadata, Money totalAmount, Instant postedAt) {
}
