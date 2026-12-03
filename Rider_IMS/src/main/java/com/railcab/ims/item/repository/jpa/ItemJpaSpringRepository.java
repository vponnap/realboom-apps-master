package com.railcab.ims.item.repository.jpa;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.ims.item.persistence.jpa.ItemEntity;

interface ItemJpaSpringRepository extends JpaRepository<ItemEntity, String> {
    Optional<ItemEntity> findBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCase(String sku);

    @Query("SELECT i FROM ItemEntity i WHERE (:query IS NULL OR :query = '' OR LOWER(i.sku) LIKE LOWER(CONCAT('%', :query, '%')) OR LOWER(i.description) LIKE LOWER(CONCAT('%', :query, '%')))")
    Page<ItemEntity> search(@Param("query") String query, Pageable pageable);
}
