package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.repository.MutualMatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaMutualMatchRepositoryImpl implements MutualMatchRepository {

    private final SpringDataMutualMatchJpaRepository springDataMutualMatchJpaRepository;
    private final MutualMatchEntityMapper mutualMatchEntityMapper;

    @Override
    public MutualMatch save(MutualMatch match) {
        var saved = springDataMutualMatchJpaRepository.save(mutualMatchEntityMapper.toEntity(match));
        return mutualMatchEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<MutualMatch> findById(String id) {
        return springDataMutualMatchJpaRepository.findById(id).map(mutualMatchEntityMapper::toDomain);
    }

    @Override
    public Optional<MutualMatch> findByProfileAIdAndProfileBId(String profileAId, String profileBId) {
        return springDataMutualMatchJpaRepository.findByProfileAIdAndProfileBId(profileAId, profileBId)
                .map(mutualMatchEntityMapper::toDomain);
    }

    @Override
    public List<MutualMatch> findByProfileAIdOrProfileBId(String profileAId, String profileBId) {
        return springDataMutualMatchJpaRepository.findByProfileAIdOrProfileBId(profileAId, profileBId).stream()
                .map(mutualMatchEntityMapper::toDomain)
                .toList();
    }

    @Override
    public long countByStatus(DomainEnums.MutualMatchStatus status) {
        return springDataMutualMatchJpaRepository.countByStatus(status);
    }

    @Override
    public List<MutualMatch> findCreatedBetween(Instant from, Instant to) {
        return springDataMutualMatchJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(mutualMatchEntityMapper::toDomain)
                .toList();
    }
}
