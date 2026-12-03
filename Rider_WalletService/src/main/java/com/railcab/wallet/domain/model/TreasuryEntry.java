package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * One movement of the treasury.
 *
 * @param id           id
 * @param appCode      the app
 * @param kind         allocation, removal or issue
 * @param amount       how much (always positive)
 * @param balanceAfter the balance after it
 * @param actor        who did it
 * @param note         free text
 * @param reference    idempotency key of the allocation, or of the grant that used the budget
 * @param createdAt    when
 */
public record TreasuryEntry(UUID id, String appCode, TreasuryEntryKind kind, Money amount, Money balanceAfter, String actor,
                            String note, String reference, Instant createdAt) {
}
