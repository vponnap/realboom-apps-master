package com.rider.customerservice.customer.repository;

import com.rider.customerservice.customer.entity.SearchHistoryEntity;

import java.util.List;

/**
 * Database-agnostic persistence port for search history. Implementations (e.g.
 * {@code jpa.SearchHistoryRepositoryImpl}) own the storage-specific details, so callers can
 * swap the backing store without touching the service layer.
 * <p>
 * Ported query shape from Rider_BookingsAPI's SearchHistoryRepositoryPort/ISearchHistoryJpaRepository.
 */
public interface SearchHistoryRepository {

    SearchHistoryEntity save(SearchHistoryEntity entry);

    List<SearchHistoryEntity> findTop10ByUserIdOrderByCreatedAtDesc(String userId);

    void deleteByUserIdAndSearchItem(String userId, String searchItem);

    void deleteByUserId(String userId);
}
