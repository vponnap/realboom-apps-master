package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataReferralJpaRepository extends JpaRepository<ReferralEntity, String> {
    List<ReferralEntity> findByReferrerProfileId(String referrerProfileId);

    List<ReferralEntity> findByAgentUserId(String agentUserId);

    List<ReferralEntity> findByReferredUserId(String referredUserId);
}
