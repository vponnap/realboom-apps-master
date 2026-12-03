package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Report;
import org.springframework.stereotype.Component;

@Component
class ReportEntityMapper {

    ReportEntity toEntity(Report report) {
        if (report == null) return null;
        return ReportEntity.builder()
                .id(report.getId())
                .reporterProfileId(report.getReporterProfileId())
                .reportedProfileId(report.getReportedProfileId())
                .reason(report.getReason())
                .notes(report.getNotes())
                .status(report.getStatus())
                .createdAt(report.getCreatedAt())
                .reviewerUserId(report.getReviewerUserId())
                .reviewedAt(report.getReviewedAt())
                .resolutionNotes(report.getResolutionNotes())
                .enforcementAction(report.getEnforcementAction())
                .build();
    }

    Report toDomain(ReportEntity entity) {
        if (entity == null) return null;
        return Report.builder()
                .id(entity.getId())
                .reporterProfileId(entity.getReporterProfileId())
                .reportedProfileId(entity.getReportedProfileId())
                .reason(entity.getReason())
                .notes(entity.getNotes())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .reviewerUserId(entity.getReviewerUserId())
                .reviewedAt(entity.getReviewedAt())
                .resolutionNotes(entity.getResolutionNotes())
                .enforcementAction(entity.getEnforcementAction())
                .build();
    }
}
