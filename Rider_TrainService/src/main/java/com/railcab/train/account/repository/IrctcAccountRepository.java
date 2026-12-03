package com.railcab.train.account.repository;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.common.PageResult;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@link IrctcAccount}. Status arguments are compared case-insensitively. A
 * duplicate {@code (user, login)} or a second non-deleted account for the same IRCTC login raises a
 * {@link org.springframework.dao.DataIntegrityViolationException}.
 */
public interface IrctcAccountRepository {

    /**
     * Inserts or updates an account.
     *
     * @param account the account
     * @return the saved account
     */
    IrctcAccount save(IrctcAccount account);

    /**
     * Finds by surrogate id.
     *
     * @param id the id
     * @return the account, if any
     */
    Optional<IrctcAccount> findById(Long id);

    /**
     * All accounts of a user regardless of status.
     *
     * @param userId the UAM user id
     * @return the accounts
     */
    List<IrctcAccount> findByUserId(String userId);

    /**
     * A user's accounts except those in a status (typically DELETED), primary first then newest first.
     *
     * @param userId         the UAM user id
     * @param excludedStatus the status to leave out
     * @return the accounts
     */
    List<IrctcAccount> findByUserIdExcludingStatus(String userId, String excludedStatus);

    /**
     * First account of a user not in the given status (primary first, newest first).
     *
     * @param userId         the UAM user id
     * @param excludedStatus the status to leave out
     * @return the account, if any
     */
    Optional<IrctcAccount> findFirstByUserIdExcludingStatus(String userId, String excludedStatus);

    /**
     * The user's primary account, unless it is in the given status.
     *
     * @param userId         the UAM user id
     * @param excludedStatus the status to leave out
     * @return the account, if any
     */
    Optional<IrctcAccount> findPrimaryByUserIdExcludingStatus(String userId, String excludedStatus);

    /**
     * An account by id, only if it belongs to the user and is not in the given status.
     *
     * @param id             the account id
     * @param userId         the UAM user id
     * @param excludedStatus the status to leave out
     * @return the account, if any
     */
    Optional<IrctcAccount> findByIdAndUserIdExcludingStatus(Long id, String userId, String excludedStatus);

    /**
     * The user's account in exactly the given status, primary first then newest first (booking flow).
     *
     * @param userId the UAM user id
     * @param status the status, usually ACTIVE
     * @return the account, if any
     */
    Optional<IrctcAccount> findFirstByUserIdAndStatus(String userId, String status);

    /**
     * Finds a user's row for an IRCTC login in any status, so a soft-deleted row can be re-activated.
     *
     * @param userId         the UAM user id
     * @param irctcUserLogin the IRCTC login (exact match)
     * @return the account, if any
     */
    Optional<IrctcAccount> findByUserIdAndIrctcUserLogin(String userId, String irctcUserLogin);

    /**
     * Finds the non-deleted account (any user) linked to an IRCTC login, case-insensitively.
     *
     * @param irctcUserLogin the IRCTC login
     * @param deletedStatus  the status that means "unlinked" (DELETED)
     * @return the account, if any
     */
    Optional<IrctcAccount> findLinkedByIrctcUserLogin(String irctcUserLogin, String deletedStatus);

    /**
     * Clears the primary flag on all of a user's accounts.
     *
     * @param userId the UAM user id
     * @return rows changed
     */
    int clearPrimaryForUser(String userId);

    /**
     * Number of distinct users that have at least one IRCTC account.
     *
     * @return the count
     */
    long countDistinctUsers();

    /**
     * Admin list, newest first.
     *
     * @param status optional exact status filter (case-insensitive); null or blank = all
     * @param search optional text matched against IRCTC login and user id
     * @param page   zero-based page
     * @param size   page size
     * @return the page
     */
    PageResult<IrctcAccount> searchForAdmin(String status, String search, int page, int size);

    /**
     * Unfiltered per-status counts (admin tab badges).
     *
     * @return one row per distinct status
     */
    List<IrctcAccountStatusCountRow> countByStatus();
}
