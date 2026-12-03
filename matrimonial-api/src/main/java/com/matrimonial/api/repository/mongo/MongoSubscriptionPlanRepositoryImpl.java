package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import com.matrimonial.api.repository.mapper.SubscriptionPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoSubscriptionPlanRepositoryImpl implements SubscriptionPlanRepository {

    private final SpringDataSubscriptionPlanMongoRepository springDataSubscriptionPlanMongoRepository;
    private final SubscriptionPlanMapper subscriptionPlanMapper;

    @Override
    public SubscriptionPlan save(SubscriptionPlan plan) {
        var saved = springDataSubscriptionPlanMongoRepository.save(subscriptionPlanMapper.toDocument(plan));
        return subscriptionPlanMapper.toDomain(saved);
    }

    @Override
    public Optional<SubscriptionPlan> findById(String id) {
        return springDataSubscriptionPlanMongoRepository.findById(id).map(subscriptionPlanMapper::toDomain);
    }

    @Override
    public List<SubscriptionPlan> findAll() {
        return springDataSubscriptionPlanMongoRepository.findAll().stream()
                .map(subscriptionPlanMapper::toDomain)
                .toList();
    }

    @Override
    public List<SubscriptionPlan> findByActiveTrue() {
        return springDataSubscriptionPlanMongoRepository.findByActiveTrue().stream()
                .map(subscriptionPlanMapper::toDomain)
                .toList();
    }
}
