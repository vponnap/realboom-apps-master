package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.model.Journal;

/**
 * A journal header (contract {@code JournalView}).
 *
 * @param journalId           journal id
 * @param journalType         type
 * @param status              POSTED or REVERSED
 * @param appCode             app
 * @param idempotencyKey      the caller's Idempotency-Key
 * @param initiatedByUserId   initiator
 * @param initiatedByRole     initiator's role
 * @param subjectUserId       affected customer or agent
 * @param referenceType       reference type
 * @param referenceId         reference id
 * @param reversalOfJournalId journal reversed by this one
 * @param description         description
 * @param correlationId       correlation id
 * @param postedAt            posting time
 * @param totalAmount         total amount
 * @param replayed            true when this answer replays an earlier request with the same key
 */
public record JournalView(String journalId, String journalType, String status, String appCode, String idempotencyKey,
                          String initiatedByUserId, String initiatedByRole, String subjectUserId,
                          String referenceType, String referenceId, String reversalOfJournalId, String description,
                          String correlationId, String postedAt, MoneyAmount totalAmount, boolean replayed) {

    /** @return the view of a journal */
    public static JournalView of(Journal j, boolean replayed) {
        return new JournalView(ViewFormat.id(j.id()), j.type().name(), j.status().name(), j.appCode(),
                j.idempotencyKey(), j.initiatedByUserId(), j.initiatedByRole(), j.subjectUserId(), j.referenceType(),
                j.referenceId(), ViewFormat.id(j.reversalOfJournalId()), j.description(), j.correlationId(),
                ViewFormat.time(j.postedAt()), ViewFormat.amount(j.totalAmount()), replayed);
    }
}
