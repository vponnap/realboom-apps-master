package com.railcab.ims.item;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Store-agnostic port. Implemented by {@code ItemMongoRepositoryAdapter} or
 * {@code ItemJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface ItemRepository {
    Item save(Item item);

    Optional<Item> findById(String id);

    Optional<Item> findBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCase(String sku);

    Page<Item> search(String query, Pageable pageable);
}
