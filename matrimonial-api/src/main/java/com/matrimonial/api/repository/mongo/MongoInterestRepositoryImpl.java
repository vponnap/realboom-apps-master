package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.mapper.InterestMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoInterestRepositoryImpl implements InterestRepository {

    private final SpringDataInterestMongoRepository springDataInterestMongoRepository;
    private final InterestMapper interestMapper;

    @Override
    public Interest save(Interest interest) {
        var saved = springDataInterestMongoRepository.save(interestMapper.toDocument(interest));
        return interestMapper.toDomain(saved);
    }

    @Override
    public Optional<Interest> findById(String id) {
        return springDataInterestMongoRepository.findById(id).map(interestMapper::toDomain);
    }

    @Override
    public Optional<Interest> findBySenderProfileIdAndReceiverProfileId(String senderProfileId, String receiverProfileId) {
        return springDataInterestMongoRepository
                .findBySenderProfileIdAndReceiverProfileId(senderProfileId, receiverProfileId)
                .map(interestMapper::toDomain);
    }

    @Override
    public List<Interest> findByReceiverProfileId(String receiverProfileId) {
        return springDataInterestMongoRepository.findByReceiverProfileId(receiverProfileId).stream()
                .map(interestMapper::toDomain)
                .toList();
    }

    @Override
    public List<Interest> findBySenderProfileId(String senderProfileId) {
        return springDataInterestMongoRepository.findBySenderProfileId(senderProfileId).stream()
                .map(interestMapper::toDomain)
                .toList();
    }

    @Override
    public List<Interest> findByStatus(DomainEnums.InterestStatus status) {
        return springDataInterestMongoRepository.findByStatus(status).stream()
                .map(interestMapper::toDomain)
                .toList();
    }

    @Override
    public void deleteById(String id) {
        springDataInterestMongoRepository.deleteById(id);
    }

    @Override
    public long count() {
        return springDataInterestMongoRepository.count();
    }

    @Override
    public long countByStatus(DomainEnums.InterestStatus status) {
        return springDataInterestMongoRepository.countByStatus(status);
    }

    @Override
    public long countBySenderProfileIdAndCreatedAtAfter(String senderProfileId, Instant since) {
        return springDataInterestMongoRepository.countBySenderProfileIdAndCreatedAtAfter(senderProfileId, since);
    }

    @Override
    public List<Interest> findCreatedBetween(Instant from, Instant to) {
        return springDataInterestMongoRepository.findCreatedBetween(from, to).stream()
                .map(interestMapper::toDomain)
                .toList();
    }
}
