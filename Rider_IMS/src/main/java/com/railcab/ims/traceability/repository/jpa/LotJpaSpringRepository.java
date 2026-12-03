package com.railcab.ims.traceability.repository.jpa;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.ims.traceability.persistence.jpa.LotEntity;

interface LotJpaSpringRepository extends JpaRepository<LotEntity, String> {

    List<LotEntity> findByItemId(String itemId);

    /**
     * FR-TRC-007 FEFO: earliest-expiring allocatable lots for an item, soonest first. Native
     * query — MySQL has no {@code NULLS LAST}, so a null expiry (never expires) is ordered last
     * via {@code order by (expiry_date is null), expiry_date asc}.
     */
    @Query(value = "select * from lots l where l.item_id = :itemId "
            + "and l.quality_status not in ('HOLD', 'REJECTED', 'QUARANTINE') "
            + "and l.recall_id is null "
            + "and (l.expiry_date is null or l.expiry_date > :asOf) "
            + "order by (l.expiry_date is null), l.expiry_date asc",
            nativeQuery = true)
    List<LotEntity> findAllocatableByItemOrderByExpiryAsc(@Param("itemId") String itemId, @Param("asOf") LocalDate asOf);

    /** FR-TRC-005: mass hold by lot range/supplier lot — matches on a lot-number prefix. */
    List<LotEntity> findByItemIdAndLotNumberStartingWith(String itemId, String prefix);

    List<LotEntity> findByRecallId(String recallId);
}
