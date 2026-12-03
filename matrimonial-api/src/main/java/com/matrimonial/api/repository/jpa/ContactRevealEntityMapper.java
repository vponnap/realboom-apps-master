package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ContactReveal;
import org.springframework.stereotype.Component;

@Component
class ContactRevealEntityMapper {

    ContactRevealEntity toEntity(ContactReveal reveal) {
        if (reveal == null) {
            return null;
        }
        return ContactRevealEntity.builder()
                .id(reveal.getId())
                .viewerProfileId(reveal.getViewerProfileId())
                .viewedProfileId(reveal.getViewedProfileId())
                .revealedAt(reveal.getRevealedAt())
                .build();
    }

    ContactReveal toDomain(ContactRevealEntity entity) {
        if (entity == null) {
            return null;
        }
        return ContactReveal.builder()
                .id(entity.getId())
                .viewerProfileId(entity.getViewerProfileId())
                .viewedProfileId(entity.getViewedProfileId())
                .revealedAt(entity.getRevealedAt())
                .build();
    }
}
