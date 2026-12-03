package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/** A report the exporting user filed against someone else - their own submission plus its outcome. */
@Data
@Builder
public class ExportedReportResponse {
    private String id;
    private String reportedProfileId;
    private String reportedProfileFullName;
    private DomainEnums.ReportReason reason;
    private String notes;
    private DomainEnums.ReportStatus status;
    private Instant createdAt;
    private String resolutionNotes;
    private DomainEnums.ReportEnforcementAction enforcementAction;
}
