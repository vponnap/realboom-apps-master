package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.model.Account;

/**
 * A ledger account.
 *
 * @param accountId   id
 * @param accountNo   number
 * @param ownerType   owner type
 * @param ownerId     owner
 * @param accountType type
 * @param appCode     app of a per-app system account, or null
 * @param normalSide  side that increases the balance
 * @param balance     balance
 * @param creditLimit credit limit
 * @param status      status
 * @param createdAt   creation time
 * @param updatedAt   last change
 */
public record AccountView(String accountId, String accountNo, String ownerType, String ownerId, String accountType,
                          String appCode, String normalSide, MoneyAmount balance, MoneyAmount creditLimit, String status,
                          String createdAt, String updatedAt) {

    /** @return the view of an account */
    public static AccountView of(Account a) {
        return new AccountView(ViewFormat.id(a.id()), a.accountNo(), a.ownerType().name(), a.ownerId(),
                a.accountType().name(), a.appCode(), a.normalSide().name(), ViewFormat.amount(a.balance()),
                ViewFormat.amount(a.creditLimit()), a.status().name(), ViewFormat.time(a.createdAt()),
                ViewFormat.time(a.updatedAt()));
    }
}
