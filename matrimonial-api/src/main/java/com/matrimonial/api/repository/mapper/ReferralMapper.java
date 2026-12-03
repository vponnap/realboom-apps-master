package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.repository.document.ReferralDocument;
import org.springframework.stereotype.Component;

@Component
public class ReferralMapper {

    public ReferralDocument toDocument(Referral referral) {
        if (referral == null) return null;
        return ReferralDocument.builder()
                .id(referral.getId())
                .code(referral.getCode())
                .referrerProfileId(referral.getReferrerProfileId())
                .agentUserId(referral.getAgentUserId())
                .rewardCredits(referral.getRewardCredits())
                .referredUserId(referral.getReferredUserId())
                .createdAt(referral.getCreatedAt())
                .build();
    }

    public Referral toDomain(ReferralDocument document) {
        if (document == null) return null;
        return Referral.builder()
                .id(document.getId())
                .code(document.getCode())
                .referrerProfileId(document.getReferrerProfileId())
                .agentUserId(document.getAgentUserId())
                .rewardCredits(document.getRewardCredits())
                .referredUserId(document.getReferredUserId())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
