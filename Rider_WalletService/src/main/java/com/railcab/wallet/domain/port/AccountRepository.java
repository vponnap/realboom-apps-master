package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Ledger accounts. */
public interface AccountRepository {

    /**
     * Creates the account when it does not exist yet (safe under concurrency: a concurrent creator wins and its
     * row is returned) and returns its id. Does not lock the row.
     *
     * @param key natural key
     * @param now creation time
     * @return the account id
     */
    UUID ensure(AccountKey key, Instant now);

    /**
     * Locks the account row for the rest of the transaction ({@code SELECT ... FOR UPDATE}) and returns its
     * current state. Postings lock several accounts through {@link #lockAll(List)} instead.
     *
     * @param id account id
     * @return the locked account
     */
    Account lock(UUID id);

    /**
     * Locks several accounts for the rest of the transaction, in exactly the given order, and returns them in that
     * order. The lock wait limit is set once for the transaction, not once per account. Callers pass the order of
     * {@link com.railcab.wallet.domain.service.AccountLockOrder}.
     *
     * @param idsInLockOrder account ids, already in lock order
     * @return the locked accounts, in the same order
     */
    List<Account> lockAll(List<UUID> idsInLockOrder);

    /**
     * Reads which of these accounts are system accounts, without loading or locking them (an account must not be
     * loaded in a transaction before it is locked).
     *
     * @param ids account ids
     * @return the ids among them that belong to system accounts
     */
    Set<UUID> systemAccountIds(Collection<UUID> ids);

    /**
     * Writes balance, credit limit, status and update time of a locked account.
     *
     * @param account new state
     */
    void update(Account account);

    /** @return the account with this natural key, if it exists (not locked) */
    Optional<Account> find(AccountKey key);

    /** @return the account with this id, if it exists (not locked) */
    Optional<Account> findById(UUID id);
}
