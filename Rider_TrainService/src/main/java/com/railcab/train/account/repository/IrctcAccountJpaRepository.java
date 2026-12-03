package com.railcab.train.account.repository;

import com.railcab.train.persistence.TenantClauses;
import com.railcab.train.account.persistence.IrctcAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Spring Data repository behind {@link IrctcAccountJpaAdapter}. */
public interface IrctcAccountJpaRepository extends JpaRepository<IrctcAccount, Long>, JpaSpecificationExecutor<IrctcAccount> {

    /** All of a user's accounts. */
    List<IrctcAccount> findByUserId(String userId);

    /** A user's accounts not in the status, primary first, newest first. */
    @Query("select a from IrctcAccount a where a.userId = :userId and upper(a.status) <> :excluded "
            + "order by a.isPrimary desc, a.createdAt desc, a.id desc")
    List<IrctcAccount> findByUserIdExcludingStatus(@Param("userId") String userId, @Param("excluded") String excluded);

    /** The user's primary account unless in the status. */
    @Query("select a from IrctcAccount a where a.userId = :userId and a.isPrimary = true and upper(a.status) <> :excluded "
            + "order by a.id desc limit 1")
    Optional<IrctcAccount> findPrimaryExcludingStatus(@Param("userId") String userId, @Param("excluded") String excluded);

    /** An owned account unless in the status. */
    @Query("select a from IrctcAccount a where a.id = :id and a.userId = :userId and upper(a.status) <> :excluded")
    Optional<IrctcAccount> findByIdAndUserIdExcludingStatus(@Param("id") Long id, @Param("userId") String userId,
                                                            @Param("excluded") String excluded);

    /** Best account in an exact status. */
    @Query("select a from IrctcAccount a where a.userId = :userId and upper(a.status) = :status "
            + "order by a.isPrimary desc, a.createdAt desc, a.id desc limit 1")
    Optional<IrctcAccount> findFirstByUserIdAndStatus(@Param("userId") String userId, @Param("status") String status);

    /** A user's row for a login. */
    Optional<IrctcAccount> findByUserIdAndIrctcUserLogin(String userId, String irctcUserLogin);

    /** Linked (non-deleted) account for a login, any user. */
    @Query("select a from IrctcAccount a where lower(a.irctcUserLogin) = lower(:login) and upper(a.status) <> :deleted "
            + "order by a.id desc limit 1")
    Optional<IrctcAccount> findLinkedByLogin(@Param("login") String login, @Param("deleted") String deleted);

    /** Clears primary flags. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update IrctcAccount a set a.isPrimary = false where a.userId = :userId and a.isPrimary = true")
    int clearPrimaryForUser(@Param("userId") String userId);

    /** Distinct users with an account. */
    @Query("select count(distinct a.userId) from IrctcAccount a where " + TenantClauses.A)
    long countDistinctUsers();

    /** Per-status counts. */
    @Query("select new com.railcab.train.account.repository.IrctcAccountStatusCountRow(a.status, count(a.id)) "
            + "from IrctcAccount a where " + TenantClauses.A + " group by a.status")
    List<IrctcAccountStatusCountRow> countByStatus();
}
