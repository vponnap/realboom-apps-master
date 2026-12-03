package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * One ledger line (design section 5.4). Append-only.
 *
 * @param id           entry id
 * @param journalId    journal
 * @param accountId    account
 * @param direction    DEBIT or CREDIT
 * @param amount       positive amount
 * @param appCode      app dimension
 * @param balanceAfter account balance right after this entry
 * @param postedAt     posting time
 */
public record LedgerEntry(UUID id, UUID journalId, UUID accountId, Direction direction, Money amount, String appCode,
                          Money balanceAfter, Instant postedAt) {
}
