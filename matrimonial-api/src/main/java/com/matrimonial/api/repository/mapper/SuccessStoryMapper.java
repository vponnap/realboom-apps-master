package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.repository.document.SuccessStoryDocument;
import org.springframework.stereotype.Component;

@Component
public class SuccessStoryMapper {

    public SuccessStoryDocument toDocument(SuccessStory successStory) {
        if (successStory == null) return null;
        return SuccessStoryDocument.builder()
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

    public SuccessStory toDomain(SuccessStoryDocument document) {
        if (document == null) return null;
        return SuccessStory.builder()
                .id(document.getId())
                .submitterProfileId(document.getSubmitterProfileId())
                .partnerProfileId(document.getPartnerProfileId())
                .title(document.getTitle())
                .story(document.getStory())
                .proposalId(document.getProposalId())
                .proofDocumentId(document.getProofDocumentId())
                .status(document.getStatus())
                .reviewerUserId(document.getReviewerUserId())
                .reviewedAt(document.getReviewedAt())
                .reviewNotes(document.getReviewNotes())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
