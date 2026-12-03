package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataSubscriptionJpaRepository extends JpaRepository<SubscriptionEntity, String> {
    List<SubscriptionEntity> findByProfileIdOrderByCreatedAtDesc(String profileId);

    List<SubscriptionEntity> findByStatus(DomainEnums.SubscriptionStatus status);
}
