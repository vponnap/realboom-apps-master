package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Spring Data access to {@code journal}. */
interface JournalJpaRepository extends JpaRepository<JournalEntity, UUID> {

    @Query("select j from JournalEntity j where j.tenantId = :tenant and j.idempotencyScope = :scope "
            + "and j.idempotencyKey = :key")
    Optional<JournalEntity> findByKey(@Param("tenant") String tenant, @Param("scope") String scope,
                                      @Param("key") String key);

    @Query("select coalesce(sum(j.totalAmount), 0) from JournalEntity j where j.tenantId = :tenant "
            + "and j.journalType = :type and j.initiatedByUserId = :user and j.status = :status "
            + "and j.postedAt >= :since")
    BigDecimal sumTotals(@Param("tenant") String tenant, @Param("type") JournalType type,
                         @Param("user") String user, @Param("status") JournalStatus status,
                         @Param("since") Instant since);

    @Query("select coalesce(sum(j.totalAmount), 0) from JournalEntity j where j.relatedJournalId = :original "
            + "and j.journalType = :type")
    BigDecimal sumRelated(@Param("original") UUID original, @Param("type") JournalType type);

    @Query("select count(j) > 0 from JournalEntity j where j.tenantId = :tenant and j.journalType = :type "
            + "and j.subjectUserId = :user and j.appCode = :app and j.status = :status")
    boolean existsFor(@Param("tenant") String tenant, @Param("type") JournalType type, @Param("user") String user,
                      @Param("app") String app, @Param("status") JournalStatus status);

    @Query("select j from JournalEntity j where j.relatedJournalId = :related and j.journalType = :type "
            + "and j.status = :status")
    Optional<JournalEntity> findRelated(@Param("related") UUID related, @Param("type") JournalType type,
                                        @Param("status") JournalStatus status);

    /** Backed by uk_journal_sale_ref for a SALE (at most one POSTED per tenant and event id). */
    @Query("select j from JournalEntity j where j.tenantId = :tenant and j.journalType = :type and j.referenceId = :ref "
            + "and j.status = :status")
    java.util.List<JournalEntity> findByReference(@Param("tenant") String tenant, @Param("type") JournalType type,
                                                  @Param("ref") String referenceId, @Param("status") JournalStatus status);

    @Query("select j from JournalEntity j where j.reversalOfJournalId = :original")
    Optional<JournalEntity> findReversal(@Param("original") UUID original);

    @Query("select j from JournalEntity j where j.tenantId = :tenant and j.journalType = :type and j.referenceId = :ref "
            + "order by j.postedAt desc, j.id desc")
    java.util.List<JournalEntity> findAllByReference(@Param("tenant") String tenant, @Param("type") JournalType type,
                                                     @Param("ref") String referenceId);

    @Query("select j from JournalEntity j where j.relatedJournalId = :related and j.journalType = :type order by j.postedAt, j.id")
    java.util.List<JournalEntity> findAllRelated(@Param("related") UUID related, @Param("type") JournalType type);
}
