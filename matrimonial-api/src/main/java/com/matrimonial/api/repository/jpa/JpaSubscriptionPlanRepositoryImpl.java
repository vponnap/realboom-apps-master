package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaSubscriptionPlanRepositoryImpl implements SubscriptionPlanRepository {

    private final SpringDataSubscriptionPlanJpaRepository springDataSubscriptionPlanJpaRepository;
    private final SubscriptionPlanEntityMapper subscriptionPlanEntityMapper;

    @Override
    public SubscriptionPlan save(SubscriptionPlan plan) {
        var saved = springDataSubscriptionPlanJpaRepository.save(subscriptionPlanEntityMapper.toEntity(plan));
        return subscriptionPlanEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<SubscriptionPlan> findById(String id) {
        return springDataSubscriptionPlanJpaRepository.findById(id).map(subscriptionPlanEntityMapper::toDomain);
    }

    @Override
    public List<SubscriptionPlan> findAll() {
        return springDataSubscriptionPlanJpaRepository.findAll().stream()
                .map(subscriptionPlanEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<SubscriptionPlan> findByActiveTrue() {
        return springDataSubscriptionPlanJpaRepository.findByActiveTrue().stream()
                .map(subscriptionPlanEntityMapper::toDomain)
                .toList();
    }
}
