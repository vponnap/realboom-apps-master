package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Subscription;

import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository {
    Subscription save(Subscription subscription);

    Optional<Subscription> findById(String id);

    List<Subscription> findByProfileIdOrderByCreatedAtDesc(String profileId);

    /** Every subscription in one status, across all customers - for ops reporting. */
    List<Subscription> findByStatus(DomainEnums.SubscriptionStatus status);
}
