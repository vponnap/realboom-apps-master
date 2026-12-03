package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.time.Instant;

/** A dispute as the screen shows it. */
public record DisputeView(String id, String journalId, String subjectUserId, MoneyAmount amount, String reason, String status,
                          String outcome, String outcomeNote, String raisedBy, Instant raisedAt, String resolvedBy,
                          Instant resolvedAt, String resolutionJournalId) {
}
