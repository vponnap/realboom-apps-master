package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.SuccessStory;
import org.springframework.stereotype.Component;

@Component
class SuccessStoryEntityMapper {

    SuccessStoryEntity toEntity(SuccessStory successStory) {
        if (successStory == null) return null;
        return SuccessStoryEntity.builder()
                .id(successStory.getId())
                .submitterProfileId(successStory.getSubmitterProfileId())
                .partnerProfileId(successStory.getPartnerProfileId())
                .title(successStory.getTitle())
                .story(successStory.getStory())
                .proposalId(successStory.getProposalId())
                .proofDocumentId(successStory.getProofDocumentId())
                .status(successStory.getStatus())
                .reviewerUserId(successStory.getReviewerUserId())
                .reviewedAt(successStory.getReviewedAt())
                .reviewNotes(successStory.getReviewNotes())
                .createdAt(successStory.getCreatedAt())
                .updatedAt(successStory.getUpdatedAt())
                .build();
    }

    SuccessStory toDomain(SuccessStoryEntity entity) {
        if (entity == null) return null;
        return SuccessStory.builder()
                .id(entity.getId())
                .submitterProfileId(entity.getSubmitterProfileId())
                .partnerProfileId(entity.getPartnerProfileId())
                .title(entity.getTitle())
                .story(entity.getStory())
                .proposalId(entity.getProposalId())
                .proofDocumentId(entity.getProofDocumentId())
                .status(entity.getStatus())
                .reviewerUserId(entity.getReviewerUserId())
                .reviewedAt(entity.getReviewedAt())
                .reviewNotes(entity.getReviewNotes())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
