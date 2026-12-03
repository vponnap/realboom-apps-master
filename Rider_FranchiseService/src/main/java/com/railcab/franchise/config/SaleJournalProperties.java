package com.railcab.franchise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Whether a posted sale that says how it was paid is booked as one Wallet SALE journal with every party's share
 * ({@code franchise.sales-journal.enabled}, environment {@code FRANCHISE_SALES_JOURNAL_ENABLED}; docs/OPERATING_MODEL_DESIGN.md,
 * section 6, and docs/FRANCHISE_PLAN.md decision D1). On by default, because Ride and matrimony send their paid sales here and
 * complete them only when the journal is booked. Off, a posting that carries a payment is refused with
 * {@code SALES_JOURNAL_DISABLED} (nothing is stored, the caller keeps the sale unpaid and retries); postings without a payment
 * are credited as before.
 */
@ConfigurationProperties(prefix = "franchise.sales-journal")
public record SaleJournalProperties(@DefaultValue("true") boolean enabled) {
}
