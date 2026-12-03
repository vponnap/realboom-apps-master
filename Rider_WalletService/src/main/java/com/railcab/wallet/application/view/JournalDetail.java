package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.util.List;

/**
 * A journal with its entries, the lots it created and the lots it drew from (contract {@code JournalDetail},
 * which extends {@code JournalView}: the header fields are repeated flat).
 *
 * @param journalId           journal id
 * @param journalType         type
 * @param status              status
 * @param appCode             app
 * @param idempotencyKey      key
 * @param initiatedByUserId   initiator
 * @param initiatedByRole     initiator role
 * @param subjectUserId       subject
 * @param referenceType       reference type
 * @param referenceId         reference id
 * @param reversalOfJournalId reversed journal
 * @param description         description
 * @param correlationId       correlation id
 * @param postedAt            posting time
 * @param totalAmount         total
 * @param replayed            always false here
 * @param entries             entries
 * @param lots                lots created by the journal
 * @param allocations         lots drawn by the journal
 */
public record JournalDetail(String journalId, String journalType, String status, String appCode,
                            String idempotencyKey, String initiatedByUserId, String initiatedByRole,
                            String subjectUserId, String referenceType, String referenceId,
                            String reversalOfJournalId, String description, String correlationId, String postedAt,
                            MoneyAmount totalAmount, boolean replayed, List<JournalEntryLine> entries, List<LotView> lots,
                            List<AllocationView> allocations) {

    /** @return the detail view */
    public static JournalDetail of(JournalView v, List<JournalEntryLine> entries, List<LotView> lots,
                                   List<AllocationView> allocations) {
        return new JournalDetail(v.journalId(), v.journalType(), v.status(), v.appCode(), v.idempotencyKey(),
                v.initiatedByUserId(), v.initiatedByRole(), v.subjectUserId(), v.referenceType(), v.referenceId(),
                v.reversalOfJournalId(), v.description(), v.correlationId(), v.postedAt(), v.totalAmount(),
                v.replayed(), entries, lots, allocations);
    }
}
