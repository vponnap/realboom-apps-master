package com.railcab.wallet.domain.model;

/**
 * What was posted in a period for one app and posting type.
 *
 * @param appCode     the app
 * @param journalType the kind of posting (GRANT, CONSUME, ...)
 * @param count       how many postings
 * @param total       their total amount
 */
public record PeriodSummaryRow(String appCode, String journalType, long count, Money total) {
}
