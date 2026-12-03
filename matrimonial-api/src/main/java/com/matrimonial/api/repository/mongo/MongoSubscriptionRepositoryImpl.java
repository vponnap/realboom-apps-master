package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.mapper.SubscriptionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoSubscriptionRepositoryImpl implements SubscriptionRepository {

    private final SpringDataSubscriptionMongoRepository springDataSubscriptionMongoRepository;
    private final SubscriptionMapper subscriptionMapper;

    @Override
    public Subscription save(Subscription subscription) {
        var saved = springDataSubscriptionMongoRepository.save(subscriptionMapper.toDocument(subscription));
        return subscriptionMapper.toDomain(saved);
    }

    @Override
    public Optional<Subscription> findById(String id) {
        return springDataSubscriptionMongoRepository.findById(id).map(subscriptionMapper::toDomain);
    }

    @Override
    public List<Subscription> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataSubscriptionMongoRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(subscriptionMapper::toDomain)
                .toList();
    }

    @Override
    public List<Subscription> findByStatus(DomainEnums.SubscriptionStatus status) {
        return springDataSubscriptionMongoRepository.findByStatus(status).stream()
                .map(subscriptionMapper::toDomain)
                .toList();
    }
}
