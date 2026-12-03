package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * A ledger account (design section 5.2). The balance is a cached projection of the account's entries; it is only
 * changed by the posting service, inside the transaction that inserts the entries, while the row is locked.
 *
 * @param id          account id
 * @param accountNo   human-readable number, e.g. {@code CW-1A2B3C4D5E6F} or {@code SYS-REV-BESTRIDE}
 * @param ownerType   CUSTOMER, AGENT or SYSTEM
 * @param ownerId     UAM user id, or {@code SYSTEM}
 * @param accountType chart-of-accounts type
 * @param appCode     app of a per-app system account, otherwise null
 * @param tenantId    tenant
 * @param normalSide  side that increases the balance
 * @param balance     cached balance
 * @param creditLimit how far below zero an agent float may go (zero for every other account)
 * @param status      ACTIVE, FROZEN or CLOSED
 * @param version     optimistic-lock version
 * @param createdAt   creation time
 * @param updatedAt   last change
 */
public record Account(UUID id, String accountNo, OwnerType ownerType, String ownerId, AccountType accountType,
                      String appCode, String tenantId, Direction normalSide, Money balance, Money creditLimit,
                      AccountStatus status, long version, Instant createdAt, Instant updatedAt) {

    /**
     * @param direction side of the entry
     * @param amount    entry amount (positive)
     * @return the balance after posting the entry: the normal side increases it, the other side decreases it
     */
    public Money balanceAfter(Direction direction, Money amount) {
        return direction == normalSide ? balance.plus(amount) : balance.minus(amount);
    }

    /** @return true for a SYSTEM account (no balance floor, never frozen) */
    public boolean isSystem() {
        return ownerType == OwnerType.SYSTEM;
    }

    /**
     * @return the lowest balance this account may reach: zero for customers and agent earnings, minus the credit
     *         limit for an agent float, none for system accounts
     */
    public Optional<Money> floor() {
        if (isSystem()) {
            return Optional.empty();
        }
        return Optional.of(accountType == AccountType.AGENT_FLOAT ? creditLimit.negate() : Money.ZERO);
    }

    /** @return balance plus credit limit: what an agent float can still load */
    public Money available() {
        return balance.plus(creditLimit);
    }

    /** @return a copy with a new balance */
    public Account withBalance(Money newBalance, Instant now) {
        return new Account(id, accountNo, ownerType, ownerId, accountType, appCode, tenantId, normalSide, newBalance,
                creditLimit, status, version, createdAt, now);
    }

    /** @return a copy with a new status */
    public Account withStatus(AccountStatus newStatus, Instant now) {
        return new Account(id, accountNo, ownerType, ownerId, accountType, appCode, tenantId, normalSide, balance,
                creditLimit, newStatus, version, createdAt, now);
    }

    /** @return a copy with a new credit limit */
    public Account withCreditLimit(Money newLimit, Instant now) {
        return new Account(id, accountNo, ownerType, ownerId, accountType, appCode, tenantId, normalSide, balance,
                newLimit, status, version, createdAt, now);
    }
}
