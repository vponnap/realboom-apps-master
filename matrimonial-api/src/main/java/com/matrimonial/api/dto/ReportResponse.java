package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportResponse {
    private String id;
    private String reporterProfileId;
    private String reportedProfileId;
    private DomainEnums.ReportReason reason;
    private String notes;
    private DomainEnums.ReportStatus status;
    private Instant createdAt;
    private String reviewerUserId;
    private Instant reviewedAt;
    private String resolutionNotes;
    private DomainEnums.ReportEnforcementAction enforcementAction;
}
