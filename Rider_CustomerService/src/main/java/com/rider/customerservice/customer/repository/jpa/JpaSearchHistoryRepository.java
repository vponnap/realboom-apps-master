package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.entity.SearchHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA binding for {@code search_history}. Not injected directly — see {@link SearchHistoryRepositoryImpl}. */
interface JpaSearchHistoryRepository extends JpaRepository<SearchHistoryEntity, String> {

    List<SearchHistoryEntity> findTop10ByUserIdOrderByCreatedAtDesc(String userId);

    void deleteByUserIdAndSearchItem(String userId, String searchItem);

    void deleteByUserId(String userId);
}
