package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Referral;

import java.util.List;

public interface ReferralRepository {
    Referral save(Referral referral);

    List<Referral> findByReferrerProfileId(String referrerProfileId);

    List<Referral> findByAgentUserId(String agentUserId);

    List<Referral> findByReferredUserId(String referredUserId);

    long count();
}
