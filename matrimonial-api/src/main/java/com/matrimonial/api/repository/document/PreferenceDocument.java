package com.matrimonial.api.repository.document;


import java.math.BigDecimal;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "preferences")
public class PreferenceDocument {
    @Id
    private String id;

    @Indexed(unique = true)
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

    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal minAnnualIncome;

    /** Currency (ISO 4217) of {@code minAnnualIncome}; absent on documents written before it existed (read as INR). */
    private String minAnnualIncomeCurrency;

    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal maxAnnualIncome;

    /** Currency (ISO 4217) of {@code maxAnnualIncome}; absent on documents written before it existed (read as INR). */
    private String maxAnnualIncomeCurrency;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
