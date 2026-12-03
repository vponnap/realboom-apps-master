package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "reports")
public class ReportEntity {

    @Id
    private String id;

    @NotBlank
    private String reporterProfileId;

    @NotBlank
    private String reportedProfileId;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.ReportReason reason;

    @Size(max = 2000)
    private String notes;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.ReportStatus status;

    @NotNull
    private Instant createdAt;

    private String reviewerUserId;

    private Instant reviewedAt;

    @Size(max = 2000)
    private String resolutionNotes;

    @Enumerated(EnumType.STRING)
    private DomainEnums.ReportEnforcementAction enforcementAction;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
