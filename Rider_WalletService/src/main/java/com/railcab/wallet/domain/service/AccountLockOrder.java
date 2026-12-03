package com.railcab.wallet.domain.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The one order in which a posting locks ledger accounts: <b>party accounts first</b> (customer wallets and held
 * balances, agent float and earnings, collector cash), in ascending id order, <b>then system accounts</b> (revenue,
 * issuance, clearing, commission expense, ...), in ascending id order.
 *
 * <p><b>Why this can never deadlock.</b> Give every account the rank {@code (isSystem, id)}. That is one total order over
 * all accounts, and it never changes: an account's owner type is fixed when the account is created and ids are unique.
 * Every posting takes all of its account locks when its ledger is opened, in ascending rank, and takes no further
 * account lock before it commits or rolls back. A deadlock needs a cycle of transactions, each waiting for an account
 * held by the next one. Each waiter already holds only accounts ranked below the one it waits for, so the ranks would
 * have to rise strictly all the way round the cycle and back to where they started, which is impossible. The same
 * holds for every posting type, because they all go through this order; a transaction that locks a single account
 * (the admin credit limit and freeze actions) waits while holding nothing, so it cannot close a cycle either.
 *
 * <p><b>Why party accounts first.</b> System accounts such as {@code SYS_APP_REVENUE} are shared by every posting of an
 * organization and app. Plain id order sometimes locked the shared revenue account first and then waited, holding it,
 * for a busy customer wallet, which stalled every other posting of that app. Locking party accounts first means the
 * shared accounts are only taken once the posting already holds everything else it needs.
 *
 * <p>Pure: it only orders ids; which ids are system accounts is read by the caller.
 */
public final class AccountLockOrder {

    private static final Comparator<UUID> NATURAL = Comparator.naturalOrder();

    private AccountLockOrder() {
    }

    /**
     * @param accountIds the accounts a posting needs (duplicates are ignored)
     * @param systemIds  which of them are system accounts
     * @return the distinct ids in lock order: party accounts by id, then system accounts by id
     */
    public static List<UUID> order(Collection<UUID> accountIds, Set<UUID> systemIds) {
        Comparator<UUID> rank = Comparator.<UUID, Boolean>comparing(systemIds::contains).thenComparing(NATURAL);
        return new LinkedHashSet<>(accountIds).stream().sorted(rank).toList();
    }
}
