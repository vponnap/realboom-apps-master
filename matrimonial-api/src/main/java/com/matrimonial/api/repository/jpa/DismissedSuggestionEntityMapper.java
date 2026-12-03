package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DismissedSuggestion;
import org.springframework.stereotype.Component;

@Component
class DismissedSuggestionEntityMapper {

    DismissedSuggestionEntity toEntity(DismissedSuggestion dismissedSuggestion) {
        if (dismissedSuggestion == null) return null;
        return DismissedSuggestionEntity.builder()
                .id(dismissedSuggestion.getId())
                .profileId(dismissedSuggestion.getProfileId())
                .dismissedProfileId(dismissedSuggestion.getDismissedProfileId())
                .createdAt(dismissedSuggestion.getCreatedAt())
                .build();
    }

    DismissedSuggestion toDomain(DismissedSuggestionEntity entity) {
        if (entity == null) return null;
        return DismissedSuggestion.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .dismissedProfileId(entity.getDismissedProfileId())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
