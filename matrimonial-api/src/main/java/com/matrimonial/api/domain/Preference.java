package com.matrimonial.api.domain;


import java.math.BigDecimal;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Preference {
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    @Min(18)
    private Integer minAge;

    @NotNull
    @Min(18)
    private Integer maxAge;

    @NotNull
    private List<String> preferredCommunities;

    @NotNull
    private List<String> preferredLocations;

    @NotNull
    private List<String> preferredEducation;

    @NotNull
    private List<String> preferredProfessions;

    @NotNull
    private List<DomainEnums.Diet> preferredDiets;

    @Min(50)
    private Integer minHeightCm;

    @Min(50)
    private Integer maxHeightCm;

    @NotNull
    private List<DomainEnums.MaritalStatus> preferredMaritalStatuses;

    private BigDecimal minAnnualIncome;

    /** Currency (ISO 4217) of {@link #minAnnualIncome}; set exactly when it is set. */
    private String minAnnualIncomeCurrency;

    private BigDecimal maxAnnualIncome;

    /** Currency (ISO 4217) of {@link #maxAnnualIncome}; set exactly when it is set. */
    private String maxAnnualIncomeCurrency;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
