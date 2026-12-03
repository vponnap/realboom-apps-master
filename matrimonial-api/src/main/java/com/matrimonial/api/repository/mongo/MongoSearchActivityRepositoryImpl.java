package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.SearchActivity;
import com.matrimonial.api.repository.SearchActivityRepository;
import com.matrimonial.api.repository.mapper.SearchActivityMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoSearchActivityRepositoryImpl implements SearchActivityRepository {
    private final SpringDataSearchActivityMongoRepository springDataSearchActivityMongoRepository;
    private final SearchActivityMapper searchActivityMapper;

    @Override
    public SearchActivity save(SearchActivity activity) {
        return searchActivityMapper.toDomain(springDataSearchActivityMongoRepository.save(searchActivityMapper.toDocument(activity)));
    }

    @Override
    public long countByProfileBetween(String profileId, Instant from, Instant to) {
        return springDataSearchActivityMongoRepository.countByProfileIdAndSearchedAtGreaterThanEqualAndSearchedAtLessThan(profileId, from, to);
    }
}
