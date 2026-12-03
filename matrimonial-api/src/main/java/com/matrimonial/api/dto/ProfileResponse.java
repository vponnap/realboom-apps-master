package com.matrimonial.api.dto;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileResponse {
    private String id;
    private String fullName;
    private DomainEnums.Gender gender;
    private LocalDate dateOfBirth;
    private DomainEnums.MaritalStatus maritalStatus;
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
    private List<String> photoIds;
    private DomainEnums.ReviewStatus reviewStatus;
    private String referralCode;
    private int completionPercentage;
    private boolean emailVerified;
    private boolean phoneVerified;
    private boolean photoVerified;
    private DomainEnums.ProfileVerificationLevel verificationLevel;
}
