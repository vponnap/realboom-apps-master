package com.railcab.ims.valuation.repository.jpa;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.valuation.persistence.jpa.PurchasePriceVarianceEntity;

interface PurchasePriceVarianceJpaSpringRepository extends JpaRepository<PurchasePriceVarianceEntity, String> {
    List<PurchasePriceVarianceEntity> findByItemIdAndLegalEntityId(String itemId, String legalEntityId);
}
