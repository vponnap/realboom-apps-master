package com.matrimonial.api.domain;


import java.math.BigDecimal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Profile {
    private String id;

    @NotBlank
    private String userId;

    @NotBlank
    @Size(max = 200)
    private String fullName;

    @NotNull
    private DomainEnums.Gender gender;

    @NotNull
    @Past
    private LocalDate dateOfBirth;

    @NotNull
    private DomainEnums.MaritalStatus maritalStatus;

    @Min(50)
    @Max(272)
    private Integer heightCm;

    @Size(max = 100)
    private String community;

    @Size(max = 100)
    private String religion;

    @Size(max = 100)
    private String motherTongue;

    @Size(max = 100)
    private String education;

    @Size(max = 100)
    private String profession;

    @PositiveOrZero
    private BigDecimal annualIncome;

    /** Currency (ISO 4217) of {@link #annualIncome}; set exactly when the income is set. */
    private String annualIncomeCurrency;

    @Size(max = 100)
    private String country;

    @Size(max = 100)
    private String state;

    @Size(max = 100)
    private String city;

    @Size(max = 2000)
    private String aboutMe;

    private DomainEnums.Diet diet;

    @Size(max = 100)
    private String gothram;

    @Size(max = 100)
    private String nakshatra;

    private DomainEnums.BodyType bodyType;

    private DomainEnums.FamilyType familyType;

    private DomainEnums.FamilyValues familyValues;

    private DomainEnums.ProfileCreatedBy createdBy;

    @NotNull
    private List<String> photoIds;

    @NotNull
    private DomainEnums.ReviewStatus reviewStatus;

    @NotBlank
    private String referralCode;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
