package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.MutualMatch;
import org.springframework.stereotype.Component;

@Component
class MutualMatchEntityMapper {

    MutualMatchEntity toEntity(MutualMatch match) {
        if (match == null) {
            return null;
        }
        return MutualMatchEntity.builder()
                .id(match.getId())
                .profileAId(match.getProfileAId())
                .profileBId(match.getProfileBId())
                .originInterestId(match.getOriginInterestId())
                .status(match.getStatus())
                .createdAt(match.getCreatedAt())
                .unmatchedAt(match.getUnmatchedAt())
                .unmatchedByProfileId(match.getUnmatchedByProfileId())
                .build();
    }

    MutualMatch toDomain(MutualMatchEntity entity) {
        if (entity == null) {
            return null;
        }
        return MutualMatch.builder()
                .id(entity.getId())
                .profileAId(entity.getProfileAId())
                .profileBId(entity.getProfileBId())
                .originInterestId(entity.getOriginInterestId())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .unmatchedAt(entity.getUnmatchedAt())
                .unmatchedByProfileId(entity.getUnmatchedByProfileId())
                .build();
    }
}
