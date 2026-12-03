package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Report {
    private String id;

    @NotBlank
    private String reporterProfileId;

    @NotBlank
    private String reportedProfileId;

    @NotNull
    private DomainEnums.ReportReason reason;

    @Size(max = 2000)
    private String notes;

    @NotNull
    private DomainEnums.ReportStatus status;

    @NotNull
    private Instant createdAt;

    private String reviewerUserId;

    private Instant reviewedAt;

    @Size(max = 2000)
    private String resolutionNotes;

    private DomainEnums.ReportEnforcementAction enforcementAction;
}
