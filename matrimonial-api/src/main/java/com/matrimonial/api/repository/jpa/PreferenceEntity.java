package com.matrimonial.api.repository.jpa;


import java.math.BigDecimal;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "preferences")
public class PreferenceEntity {

    @Id
    private String id;

    @Column(nullable = false, unique = true)
    @NotBlank
    private String profileId;

    @NotNull
    @Min(18)
    private Integer minAge;

    @NotNull
    @Min(18)
    private Integer maxAge;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_communities", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "community")
    @NotNull
    private List<String> preferredCommunities;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_locations", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "location")
    @NotNull
    private List<String> preferredLocations;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_education", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "education")
    @NotNull
    private List<String> preferredEducation;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_professions", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "profession")
    @NotNull
    private List<String> preferredProfessions;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_diets", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "diet")
    @Enumerated(EnumType.STRING)
    @NotNull
    private List<DomainEnums.Diet> preferredDiets;

    @Min(50)
    private Integer minHeightCm;

    @Min(50)
    private Integer maxHeightCm;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_marital_statuses", joinColumns = @JoinColumn(name = "preference_id"))
    @Column(name = "marital_status")
    @Enumerated(EnumType.STRING)
    @NotNull
    private List<DomainEnums.MaritalStatus> preferredMaritalStatuses;

    @Column(precision = 19, scale = 4)
    private BigDecimal minAnnualIncome;

    /** Currency (ISO 4217) of {@code minAnnualIncome}; set exactly when it is set (checked by the table). */
    @Column(length = 3)
    private String minAnnualIncomeCurrency;

    @Column(precision = 19, scale = 4)
    private BigDecimal maxAnnualIncome;

    /** Currency (ISO 4217) of {@code maxAnnualIncome}; set exactly when it is set (checked by the table). */
    @Column(length = 3)
    private String maxAnnualIncomeCurrency;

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
