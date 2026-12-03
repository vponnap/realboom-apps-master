package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.RmAssignment;
import org.springframework.stereotype.Component;

@Component
class RmAssignmentEntityMapper {

    RmAssignmentEntity toEntity(RmAssignment rmAssignment) {
        if (rmAssignment == null) {
            return null;
        }
        return RmAssignmentEntity.builder()
                .id(rmAssignment.getId())
                .profileId(rmAssignment.getProfileId())
                .opsUserId(rmAssignment.getOpsUserId())
                .assignedAt(rmAssignment.getAssignedAt())
                .updatedAt(rmAssignment.getUpdatedAt())
                .build();
    }

    RmAssignment toDomain(RmAssignmentEntity entity) {
        if (entity == null) {
            return null;
        }
        return RmAssignment.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .opsUserId(entity.getOpsUserId())
                .assignedAt(entity.getAssignedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
