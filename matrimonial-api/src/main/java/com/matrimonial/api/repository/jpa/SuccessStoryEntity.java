package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.Column;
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
@Table(name = "success_stories")
public class SuccessStoryEntity {

    @Id
    private String id;

    @NotBlank
    private String submitterProfileId;

    @NotBlank
    private String partnerProfileId;

    @NotBlank
    @Size(max = 200)
    private String title;

    @Column(length = 5000)
    @NotBlank
    @Size(max = 5000)
    private String story;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.ReviewStatus status;
    private String proposalId;

    private String proofDocumentId;


    private String reviewerUserId;

    private Instant reviewedAt;

    @Column(length = 1000)
    @Size(max = 1000)
    private String reviewNotes;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
