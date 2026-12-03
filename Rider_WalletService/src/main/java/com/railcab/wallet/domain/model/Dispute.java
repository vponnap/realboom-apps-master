package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A question about a posting or a person's balance.
 *
 * @param id                  id
 * @param tenantId            organization
 * @param journalId           the disputed posting, if any
 * @param subjectUserId       the person it concerns (the posting's subject when a posting is named)
 * @param amount              the amount in question, if known
 * @param reason              why it is disputed
 * @param status              OPEN until resolved
 * @param outcome             how it was resolved
 * @param outcomeNote         the resolver's note
 * @param raisedBy            who raised it
 * @param raisedAt            when
 * @param requestKey          idempotency key of the raise, so a repeat is the same dispute
 * @param resolvedBy          who resolved it
 * @param resolvedAt          when
 * @param resolutionJournalId the reversal or write-off posting made by the resolution
 */
public record Dispute(UUID id, String tenantId, UUID journalId, String subjectUserId, Money amount, String reason,
                      DisputeStatus status, DisputeOutcome outcome, String outcomeNote, String raisedBy, Instant raisedAt,
                      String requestKey, String resolvedBy, Instant resolvedAt, UUID resolutionJournalId) {
}
