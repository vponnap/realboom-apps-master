package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.RmNote;
import org.springframework.stereotype.Component;

@Component
class RmNoteEntityMapper {

    RmNoteEntity toEntity(RmNote rmNote) {
        if (rmNote == null) {
            return null;
        }
        return RmNoteEntity.builder()
                .id(rmNote.getId())
                .profileId(rmNote.getProfileId())
                .opsUserId(rmNote.getOpsUserId())
                .note(rmNote.getNote())
                .createdAt(rmNote.getCreatedAt())
                .build();
    }

    RmNote toDomain(RmNoteEntity entity) {
        if (entity == null) {
            return null;
        }
        return RmNote.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .opsUserId(entity.getOpsUserId())
                .note(entity.getNote())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
