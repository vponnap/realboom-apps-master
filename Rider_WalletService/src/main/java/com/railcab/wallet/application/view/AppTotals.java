package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * Per-app credit and debit totals of one account (the "credit ledger" and "debit ledger" of an app).
 *
 * @param appCode     app
 * @param totalCredit sum of CREDIT entries in that app
 * @param totalDebit  sum of DEBIT entries in that app
 * @param lastEntryAt time of the latest entry, or null
 */
public record AppTotals(String appCode, MoneyAmount totalCredit, MoneyAmount totalDebit, String lastEntryAt) {
}
