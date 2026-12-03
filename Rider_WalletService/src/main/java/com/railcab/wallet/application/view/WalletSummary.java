package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.util.List;

/**
 * A customer's wallet: one balance usable in every app, plus the per-app breakdown. Zero balances and null ids
 * when the customer has no account yet.
 *
 * @param userId    customer
 * @param accountId CUSTOMER_WALLET account id, or null
 * @param accountNo account number, or null
 * @param status    account status (ACTIVE when there is no account yet)
 * @param balance   spendable credits
 * @param held      credits reserved by open holds
 * @param perApp    per-app totals of the wallet account
 */
public record WalletSummary(String userId, String accountId, String accountNo, String status, MoneyAmount balance,
                            MoneyAmount held, List<AppTotals> perApp) {
}
