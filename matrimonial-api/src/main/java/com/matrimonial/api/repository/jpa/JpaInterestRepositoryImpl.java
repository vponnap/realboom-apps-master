package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.repository.InterestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaInterestRepositoryImpl implements InterestRepository {

    private final SpringDataInterestJpaRepository springDataInterestJpaRepository;
    private final InterestEntityMapper interestEntityMapper;

    @Override
    public Interest save(Interest interest) {
        var saved = springDataInterestJpaRepository.save(interestEntityMapper.toEntity(interest));
        return interestEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<Interest> findById(String id) {
        return springDataInterestJpaRepository.findById(id).map(interestEntityMapper::toDomain);
    }

    @Override
    public Optional<Interest> findBySenderProfileIdAndReceiverProfileId(String senderProfileId, String receiverProfileId) {
        return springDataInterestJpaRepository
                .findBySenderProfileIdAndReceiverProfileId(senderProfileId, receiverProfileId)
                .map(interestEntityMapper::toDomain);
    }

    @Override
    public List<Interest> findByReceiverProfileId(String receiverProfileId) {
        return springDataInterestJpaRepository.findByReceiverProfileId(receiverProfileId).stream()
                .map(interestEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Interest> findBySenderProfileId(String senderProfileId) {
        return springDataInterestJpaRepository.findBySenderProfileId(senderProfileId).stream()
                .map(interestEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Interest> findByStatus(DomainEnums.InterestStatus status) {
        return springDataInterestJpaRepository.findByStatus(status).stream()
                .map(interestEntityMapper::toDomain)
                .toList();
    }

    @Override
    public void deleteById(String id) {
        springDataInterestJpaRepository.deleteById(id);
    }

    @Override
    public long count() {
        return springDataInterestJpaRepository.count();
    }

    @Override
    public long countByStatus(DomainEnums.InterestStatus status) {
        return springDataInterestJpaRepository.countByStatus(status);
    }

    @Override
    public long countBySenderProfileIdAndCreatedAtAfter(String senderProfileId, Instant since) {
        return springDataInterestJpaRepository.countBySenderProfileIdAndCreatedAtAfter(senderProfileId, since);
    }

    @Override
    public List<Interest> findCreatedBetween(Instant from, Instant to) {
        return springDataInterestJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(interestEntityMapper::toDomain)
                .toList();
    }
}
