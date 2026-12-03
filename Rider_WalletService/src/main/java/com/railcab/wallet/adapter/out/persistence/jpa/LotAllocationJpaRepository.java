package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.AllocationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/** Spring Data access to {@code lot_allocation}. */
interface LotAllocationJpaRepository extends JpaRepository<LotAllocationEntity, UUID> {

    @Query("select a from LotAllocationEntity a where a.consumeJournalId = :journal order by a.seq")
    List<LotAllocationEntity> findByJournal(@Param("journal") UUID journal);

    @Query("select a from LotAllocationEntity a where a.holdId = :hold and a.status = :status order by a.seq")
    List<LotAllocationEntity> findByHoldAndStatus(@Param("hold") UUID hold, @Param("status") AllocationStatus status);
}
