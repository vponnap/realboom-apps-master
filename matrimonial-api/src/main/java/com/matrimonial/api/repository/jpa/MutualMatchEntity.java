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
@Table(name = "mutual_matches")
public class MutualMatchEntity {

    @Id
    private String id;

    @NotBlank
    @Column(name = "profile_a_id")
    private String profileAId;

    @NotBlank
    @Column(name = "profile_b_id")
    private String profileBId;

    private String originInterestId;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.MutualMatchStatus status;

    @NotNull
    private Instant createdAt;

    private Instant unmatchedAt;

    private String unmatchedByProfileId;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
