package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * One entry of a journal with its account.
 *
 * @param accountId    account id
 * @param accountNo    account number
 * @param accountType  account type
 * @param ownerType    owner type
 * @param ownerId      owner
 * @param direction    DEBIT or CREDIT
 * @param amount       amount
 * @param appCode      app
 * @param balanceAfter account balance after the entry
 */
public record JournalEntryLine(String accountId, String accountNo, String accountType, String ownerType,
                               String ownerId, String direction, MoneyAmount amount, String appCode, MoneyAmount balanceAfter) {
}
