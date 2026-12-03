package com.matrimonial.api.repository;

import com.matrimonial.api.domain.SubscriptionPlan;

import java.util.List;
import java.util.Optional;

public interface SubscriptionPlanRepository {
    SubscriptionPlan save(SubscriptionPlan plan);

    Optional<SubscriptionPlan> findById(String id);

    List<SubscriptionPlan> findAll();

    List<SubscriptionPlan> findByActiveTrue();
}
