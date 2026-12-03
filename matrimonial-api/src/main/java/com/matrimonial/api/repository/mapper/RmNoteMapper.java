package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.RmNote;
import com.matrimonial.api.repository.document.RmNoteDocument;
import org.springframework.stereotype.Component;

@Component
public class RmNoteMapper {

    public RmNoteDocument toDocument(RmNote rmNote) {
        if (rmNote == null) {
            return null;
        }
        return RmNoteDocument.builder()
                .id(rmNote.getId())
                .profileId(rmNote.getProfileId())
                .opsUserId(rmNote.getOpsUserId())
                .note(rmNote.getNote())
                .createdAt(rmNote.getCreatedAt())
                .build();
    }

    public RmNote toDomain(RmNoteDocument document) {
        if (document == null) {
            return null;
        }
        return RmNote.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .opsUserId(document.getOpsUserId())
                .note(document.getNote())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
