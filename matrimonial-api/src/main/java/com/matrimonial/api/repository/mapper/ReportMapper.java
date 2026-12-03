package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Report;
import com.matrimonial.api.repository.document.ReportDocument;
import org.springframework.stereotype.Component;

@Component
public class ReportMapper {

    public ReportDocument toDocument(Report report) {
        if (report == null) return null;
        return ReportDocument.builder()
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

    public Report toDomain(ReportDocument document) {
        if (document == null) return null;
        return Report.builder()
                .id(document.getId())
                .reporterProfileId(document.getReporterProfileId())
                .reportedProfileId(document.getReportedProfileId())
                .reason(document.getReason())
                .notes(document.getNotes())
                .status(document.getStatus())
                .createdAt(document.getCreatedAt())
                .reviewerUserId(document.getReviewerUserId())
                .reviewedAt(document.getReviewedAt())
                .resolutionNotes(document.getResolutionNotes())
                .enforcementAction(document.getEnforcementAction())
                .build();
    }
}
