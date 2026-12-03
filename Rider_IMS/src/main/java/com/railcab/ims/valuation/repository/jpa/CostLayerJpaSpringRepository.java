package com.railcab.ims.valuation.repository.jpa;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.ims.valuation.persistence.jpa.CostLayerEntity;

interface CostLayerJpaSpringRepository extends JpaRepository<CostLayerEntity, String> {

    List<CostLayerEntity> findByItemIdAndLegalEntityIdAndRemainingQuantityGreaterThanOrderByReceivedAtAsc(
            String itemId, String legalEntityId, BigDecimal remainingQuantity);

    List<CostLayerEntity> findByItemIdAndLegalEntityIdAndRemainingQuantityGreaterThanOrderByReceivedAtDesc(
            String itemId, String legalEntityId, BigDecimal remainingQuantity);

    Optional<CostLayerEntity> findBySerialNumber(String serialNumber);

    @Query("SELECT COALESCE(SUM(c.remainingQuantity * c.unitCost), 0) FROM CostLayerEntity c "
            + "WHERE c.itemId = :itemId AND c.legalEntityId = :legalEntityId")
    BigDecimal totalValue(@Param("itemId") String itemId, @Param("legalEntityId") String legalEntityId);
}
