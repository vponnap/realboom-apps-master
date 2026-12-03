package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Referral;
import org.springframework.stereotype.Component;

@Component
class ReferralEntityMapper {

    ReferralEntity toEntity(Referral referral) {
        if (referral == null) return null;
        return ReferralEntity.builder()
                .id(referral.getId())
                .code(referral.getCode())
                .referrerProfileId(referral.getReferrerProfileId())
                .agentUserId(referral.getAgentUserId())
                .rewardCredits(referral.getRewardCredits())
                .referredUserId(referral.getReferredUserId())
                .createdAt(referral.getCreatedAt())
                .build();
    }

    Referral toDomain(ReferralEntity entity) {
        if (entity == null) return null;
        return Referral.builder()
                .id(entity.getId())
                .code(entity.getCode())
                .referrerProfileId(entity.getReferrerProfileId())
                .agentUserId(entity.getAgentUserId())
                .rewardCredits(entity.getRewardCredits())
                .referredUserId(entity.getReferredUserId())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
