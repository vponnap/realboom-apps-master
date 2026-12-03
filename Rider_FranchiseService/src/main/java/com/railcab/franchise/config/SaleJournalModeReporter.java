package com.railcab.franchise.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * States at startup whether paid sales are booked as Wallet SALE journals ({@code franchise.sales-journal.enabled}), so an
 * operator can see from the log why Ride or matrimony sales stay unpaid (journal off: postings with a payment are refused).
 */
@Component
public class SaleJournalModeReporter {

    private static final Logger log = LoggerFactory.getLogger(SaleJournalModeReporter.class);

    private final SaleJournalProperties properties;

    public SaleJournalModeReporter(SaleJournalProperties properties) {
        this.properties = properties;
    }

    /** Logs the mode once the application is ready; returns the message for tests. */
    @EventListener(ApplicationReadyEvent.class)
    public String report() {
        if (properties.enabled()) {
            String message = "Sales journal ON (franchise.sales-journal.enabled=true): paid sales are booked as one Wallet SALE journal";
            log.info(message);
            return message;
        }
        String message = "Sales journal OFF (franchise.sales-journal.enabled=false): postings that carry a payment are refused with "
                + "SALES_JOURNAL_DISABLED and their callers keep the sale unpaid";
        log.warn(message);
        return message;
    }
}
