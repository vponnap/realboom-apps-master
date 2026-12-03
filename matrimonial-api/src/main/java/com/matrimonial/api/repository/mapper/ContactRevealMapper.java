package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.ContactReveal;
import com.matrimonial.api.repository.document.ContactRevealDocument;
import org.springframework.stereotype.Component;

@Component
public class ContactRevealMapper {

    public ContactRevealDocument toDocument(ContactReveal reveal) {
        if (reveal == null) {
            return null;
        }
        return ContactRevealDocument.builder()
                .id(reveal.getId())
                .viewerProfileId(reveal.getViewerProfileId())
                .viewedProfileId(reveal.getViewedProfileId())
                .revealedAt(reveal.getRevealedAt())
                .build();
    }

    public ContactReveal toDomain(ContactRevealDocument document) {
        if (document == null) {
            return null;
        }
        return ContactReveal.builder()
                .id(document.getId())
                .viewerProfileId(document.getViewerProfileId())
                .viewedProfileId(document.getViewedProfileId())
                .revealedAt(document.getRevealedAt())
                .build();
    }
}
