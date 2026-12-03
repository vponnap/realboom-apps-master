package com.railcab.ims.ledger.repository.jpa;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.ims.ledger.persistence.jpa.StockBucketBalanceEntity;

interface StockBucketBalanceJpaSpringRepository extends JpaRepository<StockBucketBalanceEntity, String> {

    List<StockBucketBalanceEntity> findByLocationId(String locationId);

    @Query("""
            SELECT b FROM StockBucketBalanceEntity b WHERE
            (:legalEntityId IS NULL OR b.legalEntityId = :legalEntityId) AND
            (:siteId IS NULL OR b.siteId = :siteId) AND
            (:locationId IS NULL OR b.locationId = :locationId) AND
            (:itemId IS NULL OR b.itemId = :itemId) AND
            (:lot IS NULL OR b.lot = :lot) AND
            (:serial IS NULL OR b.serial = :serial)
            """)
    Page<StockBucketBalanceEntity> search(@Param("legalEntityId") String legalEntityId, @Param("siteId") String siteId,
            @Param("locationId") String locationId, @Param("itemId") String itemId, @Param("lot") String lot,
            @Param("serial") String serial, Pageable pageable);

    @Query("SELECT COUNT(b) FROM StockBucketBalanceEntity b WHERE b.itemId = :itemId AND b.quantity <> 0")
    long countNonZeroForItem(@Param("itemId") String itemId);
}
