package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.repository.document.MutualMatchDocument;
import org.springframework.stereotype.Component;

@Component
public class MutualMatchMapper {

    public MutualMatchDocument toDocument(MutualMatch match) {
        if (match == null) {
            return null;
        }
        return MutualMatchDocument.builder()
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

    public MutualMatch toDomain(MutualMatchDocument document) {
        if (document == null) {
            return null;
        }
        return MutualMatch.builder()
                .id(document.getId())
                .profileAId(document.getProfileAId())
                .profileBId(document.getProfileBId())
                .originInterestId(document.getOriginInterestId())
                .status(document.getStatus())
                .createdAt(document.getCreatedAt())
                .unmatchedAt(document.getUnmatchedAt())
                .unmatchedByProfileId(document.getUnmatchedByProfileId())
                .build();
    }
}
