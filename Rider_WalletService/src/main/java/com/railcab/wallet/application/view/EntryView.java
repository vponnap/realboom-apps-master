package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * One ledger line as shown in a transaction history.
 *
 * @param entryId            entry id
 * @param journalId          journal id
 * @param journalType        journal type
 * @param direction          DEBIT or CREDIT
 * @param amount             amount
 * @param appCode            app
 * @param balanceAfter       account balance after the entry
 * @param postedAt           posting time
 * @param description        journal description
 * @param referenceType      journal reference type
 * @param referenceId        journal reference id
 * @param counterpartyUserId the other customer or agent in the journal, if any
 * @param journalStatus      POSTED or REVERSED
 */
public record EntryView(String entryId, String journalId, String journalType, String direction, MoneyAmount amount,
                        String appCode, MoneyAmount balanceAfter, String postedAt, String description,
                        String referenceType, String referenceId, String counterpartyUserId, String journalStatus) {
}
