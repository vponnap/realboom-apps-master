package com.matrimonial.api.repository.jpa;


import java.math.BigDecimal;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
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
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "profiles")
public class ProfileEntity {

    @Id
    private String id;

    @Column(nullable = false, unique = true)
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
    @Column(precision = 19, scale = 4)
    private BigDecimal annualIncome;

    /** Currency (ISO 4217) of {@code annualIncome}; set exactly when the income is set (checked by the table). */
    @Column(length = 3)
    private String annualIncomeCurrency;

    @Size(max = 100)
    private String country;

    @Size(max = 100)
    private String state;

    @Size(max = 100)
    private String city;

    @Column(length = 2000)
    @Size(max = 2000)
    private String aboutMe;

    @Enumerated(EnumType.STRING)
    private DomainEnums.Diet diet;

    @Size(max = 100)
    private String gothram;

    @Size(max = 100)
    private String nakshatra;

    @Enumerated(EnumType.STRING)
    private DomainEnums.BodyType bodyType;

    @Enumerated(EnumType.STRING)
    private DomainEnums.FamilyType familyType;

    @Enumerated(EnumType.STRING)
    private DomainEnums.FamilyValues familyValues;

    @Enumerated(EnumType.STRING)
    private DomainEnums.ProfileCreatedBy createdBy;

    @ElementCollection(fetch = jakarta.persistence.FetchType.EAGER)
    @CollectionTable(name = "profile_photo_ids", joinColumns = @JoinColumn(name = "profile_id"))
    @OrderColumn(name = "position")
    @Column(name = "photo_id")
    @NotNull
    private List<String> photoIds;

    @Enumerated(EnumType.STRING)
    @NotNull
    private DomainEnums.ReviewStatus reviewStatus;

    @Column(unique = true)
    @NotBlank
    private String referralCode;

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
