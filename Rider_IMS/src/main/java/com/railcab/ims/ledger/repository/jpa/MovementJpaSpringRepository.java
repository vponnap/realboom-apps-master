package com.railcab.ims.ledger.repository.jpa;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.ims.ledger.persistence.jpa.MovementEntity;

interface MovementJpaSpringRepository extends JpaRepository<MovementEntity, String> {

    List<MovementEntity> findByMovementSetId(String movementSetId);

    @Query("SELECT m FROM MovementEntity m WHERE m.sourceBucketKey = :key OR m.destBucketKey = :key ORDER BY m.postedAt DESC")
    Page<MovementEntity> findByBucketKey(@Param("key") String bucketKey, Pageable pageable);

    boolean existsBySourceItemIdOrDestItemId(String sourceItemId, String destItemId);

    @Query("""
            SELECT m FROM MovementEntity m WHERE
            (m.sourceItemId = :itemId AND m.sourceLot = :lot) OR (m.destItemId = :itemId AND m.destLot = :lot)
            ORDER BY m.postedAt ASC
            """)
    List<MovementEntity> findByItemIdAndLotOrderByPostedAtAsc(@Param("itemId") String itemId, @Param("lot") String lot);
}
