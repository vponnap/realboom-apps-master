package com.matrimonial.api.dto;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import lombok.Data;

import java.time.LocalDate;

@Data
public class UpdateProfileRequest {

    @NotBlank(message = "{validation.profile.fullName.notBlank}")
    private String fullName;

    @NotNull(message = "{validation.profile.gender.notNull}")
    private DomainEnums.Gender gender;

    @NotNull(message = "{validation.profile.dateOfBirth.notNull}")
    @Past(message = "{validation.profile.dateOfBirth.past}")
    private LocalDate dateOfBirth;

    @NotNull(message = "{validation.profile.maritalStatus.notNull}")
    private DomainEnums.MaritalStatus maritalStatus;

    @Min(value = 50, message = "{validation.profile.heightCm.min}")
    @Max(value = 272, message = "{validation.profile.heightCm.max}")
    private Integer heightCm;

    private String community;
    private String religion;
    private String motherTongue;
    private String education;
    private String profession;
    /** Annual income {code, value} (money stage 3; a legacy bare number is read in the deployment currency). */
    private Money annualIncome;
    private String country;
    private String state;
    private String city;
    private String aboutMe;
    private DomainEnums.Diet diet;
    private String gothram;
    private String nakshatra;
    private DomainEnums.BodyType bodyType;
    private DomainEnums.FamilyType familyType;
    private DomainEnums.FamilyValues familyValues;
    private DomainEnums.ProfileCreatedBy createdBy;
}
