package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.mapper.MutualMatchMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoMutualMatchRepositoryImpl implements MutualMatchRepository {

    private final SpringDataMutualMatchMongoRepository springDataMutualMatchMongoRepository;
    private final MutualMatchMapper mutualMatchMapper;

    @Override
    public MutualMatch save(MutualMatch match) {
        var saved = springDataMutualMatchMongoRepository.save(mutualMatchMapper.toDocument(match));
        return mutualMatchMapper.toDomain(saved);
    }

    @Override
    public Optional<MutualMatch> findById(String id) {
        return springDataMutualMatchMongoRepository.findById(id).map(mutualMatchMapper::toDomain);
    }

    @Override
    public Optional<MutualMatch> findByProfileAIdAndProfileBId(String profileAId, String profileBId) {
        return springDataMutualMatchMongoRepository.findByProfileAIdAndProfileBId(profileAId, profileBId)
                .map(mutualMatchMapper::toDomain);
    }

    @Override
    public List<MutualMatch> findByProfileAIdOrProfileBId(String profileAId, String profileBId) {
        return springDataMutualMatchMongoRepository.findByProfileAIdOrProfileBId(profileAId, profileBId).stream()
                .map(mutualMatchMapper::toDomain)
                .toList();
    }

    @Override
    public long countByStatus(DomainEnums.MutualMatchStatus status) {
        return springDataMutualMatchMongoRepository.countByStatus(status);
    }

    @Override
    public List<MutualMatch> findCreatedBetween(Instant from, Instant to) {
        return springDataMutualMatchMongoRepository.findCreatedBetween(from, to).stream()
                .map(mutualMatchMapper::toDomain)
                .toList();
    }
}
