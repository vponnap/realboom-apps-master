package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.entity.SearchHistoryEntity;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/** JPA/Postgres adapter for {@link SearchHistoryRepository}. */
@Repository
@RequiredArgsConstructor
class SearchHistoryRepositoryImpl implements SearchHistoryRepository {

    private final JpaSearchHistoryRepository jpaRepository;

    @Override
    public SearchHistoryEntity save(SearchHistoryEntity entry) {
        return jpaRepository.save(entry);
    }

    @Override
    public List<SearchHistoryEntity> findTop10ByUserIdOrderByCreatedAtDesc(String userId) {
        return jpaRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId);
    }

    @Override
    public void deleteByUserIdAndSearchItem(String userId, String searchItem) {
        jpaRepository.deleteByUserIdAndSearchItem(userId, searchItem);
    }

    @Override
    public void deleteByUserId(String userId) {
        jpaRepository.deleteByUserId(userId);
    }
}
