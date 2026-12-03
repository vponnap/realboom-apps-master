package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.SearchActivity;
import com.matrimonial.api.repository.SearchActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaSearchActivityRepositoryImpl implements SearchActivityRepository {
    private final SpringDataSearchActivityJpaRepository springDataSearchActivityJpaRepository;
    private final SearchActivityEntityMapper searchActivityEntityMapper;

    @Override
    public SearchActivity save(SearchActivity activity) {
        return searchActivityEntityMapper.toDomain(springDataSearchActivityJpaRepository.save(searchActivityEntityMapper.toEntity(activity)));
    }

    @Override
    public long countByProfileBetween(String profileId, Instant from, Instant to) {
        return springDataSearchActivityJpaRepository.countByProfileIdAndSearchedAtGreaterThanEqualAndSearchedAtLessThan(profileId, from, to);
    }
}
