package com.matrimonial.api.service.sales;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Posts recorded matrimony sales to the Wallet-only ledger in the background ({@link MatrimonySalesJournalService#postDue()}), then
 * applies the reversals of refunded sales ({@link MatrimonySaleReversalService#applyDue()}). Exists only while
 * {@code app.sales-journal.enabled} is on. Safe on several instances: every call carries the sale's or the reversal's event id, which
 * the franchise ledger and Wallet store once, and a row changed by another instance meanwhile is skipped (optimistic lock) and picked
 * up next run.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.sales-journal.enabled", havingValue = "true")
public class MatrimonySalesJournalJob {

    private final MatrimonySalesJournalService sales;
    private final MatrimonySaleReversalService reversals;

    @Scheduled(fixedDelayString = "${app.sales-journal.poll-ms:60000}", initialDelayString = "${app.sales-journal.poll-ms:60000}")
    public void run() {
        sales.postDue();
        reversals.applyDue();
    }
}
