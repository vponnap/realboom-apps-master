package com.railcab.wallet.application.view;

import java.util.List;

/**
 * Per-app totals of one account.
 *
 * @param accountId account
 * @param perApp    totals per app
 */
public record AccountPerApp(String accountId, List<AppTotals> perApp) {
}
