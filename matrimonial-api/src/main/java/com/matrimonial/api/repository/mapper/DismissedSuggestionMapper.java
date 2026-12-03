package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.DismissedSuggestion;
import com.matrimonial.api.repository.document.DismissedSuggestionDocument;
import org.springframework.stereotype.Component;

@Component
public class DismissedSuggestionMapper {

    public DismissedSuggestionDocument toDocument(DismissedSuggestion dismissedSuggestion) {
        if (dismissedSuggestion == null) return null;
        return DismissedSuggestionDocument.builder()
                .id(dismissedSuggestion.getId())
                .profileId(dismissedSuggestion.getProfileId())
                .dismissedProfileId(dismissedSuggestion.getDismissedProfileId())
                .createdAt(dismissedSuggestion.getCreatedAt())
                .build();
    }

    public DismissedSuggestion toDomain(DismissedSuggestionDocument document) {
        if (document == null) return null;
        return DismissedSuggestion.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .dismissedProfileId(document.getDismissedProfileId())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
