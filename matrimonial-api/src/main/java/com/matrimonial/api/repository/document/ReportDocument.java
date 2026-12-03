package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "reports")
public class ReportDocument {
    @Id
    private String id;

    @NotBlank
    private String reporterProfileId;

    @NotBlank
    private String reportedProfileId;

    @NotNull
    private DomainEnums.ReportReason reason;

    @Size(max = 2000)
    private String notes;

    @Indexed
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
