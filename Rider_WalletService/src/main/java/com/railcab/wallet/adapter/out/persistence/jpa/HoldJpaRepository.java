package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.HoldStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Spring Data access to {@code wallet_hold}. */
interface HoldJpaRepository extends JpaRepository<HoldEntity, UUID> {

    @Query("select h from HoldEntity h where h.holdJournalId = :journal or h.closeJournalId = :journal")
    Optional<HoldEntity> findByJournal(@Param("journal") UUID journal);

    @Query("select h.id from HoldEntity h where h.status = :status and h.expiresAt < :now order by h.expiresAt")
    List<UUID> findExpired(@Param("status") HoldStatus status, @Param("now") Instant now, Pageable page);
}
