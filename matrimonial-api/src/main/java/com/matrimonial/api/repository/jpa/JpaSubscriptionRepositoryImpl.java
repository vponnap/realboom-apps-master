package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaSubscriptionRepositoryImpl implements SubscriptionRepository {

    private final SpringDataSubscriptionJpaRepository springDataSubscriptionJpaRepository;
    private final SubscriptionEntityMapper subscriptionEntityMapper;

    @Override
    public Subscription save(Subscription subscription) {
        var saved = springDataSubscriptionJpaRepository.save(subscriptionEntityMapper.toEntity(subscription));
        return subscriptionEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<Subscription> findById(String id) {
        return springDataSubscriptionJpaRepository.findById(id).map(subscriptionEntityMapper::toDomain);
    }

    @Override
    public List<Subscription> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataSubscriptionJpaRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(subscriptionEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Subscription> findByStatus(DomainEnums.SubscriptionStatus status) {
        return springDataSubscriptionJpaRepository.findByStatus(status).stream()
                .map(subscriptionEntityMapper::toDomain)
                .toList();
    }
}
