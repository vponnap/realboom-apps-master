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
@Table(name = "profile_reviews")
public class ProfileReviewEntity {

    @Id
    private String id;

    @Column(nullable = false)
    @NotBlank
    private String profileId;

    @Enumerated(EnumType.STRING)
    @NotNull
    private DomainEnums.ReviewStatus status;

    @Column(nullable = false)
    @NotBlank
    private String reviewerUserId;

    @NotNull
    private Instant reviewedAt;

    @Column(length = 1000)
    @Size(max = 1000)
    private String notes;

    @NotNull
    private Instant createdAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
