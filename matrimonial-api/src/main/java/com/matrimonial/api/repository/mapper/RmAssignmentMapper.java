package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.RmAssignment;
import com.matrimonial.api.repository.document.RmAssignmentDocument;
import org.springframework.stereotype.Component;

@Component
public class RmAssignmentMapper {

    public RmAssignmentDocument toDocument(RmAssignment rmAssignment) {
        if (rmAssignment == null) {
            return null;
        }
        return RmAssignmentDocument.builder()
                .id(rmAssignment.getId())
                .profileId(rmAssignment.getProfileId())
                .opsUserId(rmAssignment.getOpsUserId())
                .assignedAt(rmAssignment.getAssignedAt())
                .updatedAt(rmAssignment.getUpdatedAt())
                .build();
    }

    public RmAssignment toDomain(RmAssignmentDocument document) {
        if (document == null) {
            return null;
        }
        return RmAssignment.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .opsUserId(document.getOpsUserId())
                .assignedAt(document.getAssignedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
