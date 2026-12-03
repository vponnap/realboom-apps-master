package com.matrimonial.api.dto;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Privacy-gated view of another user's profile. Basic fields are always shown;
 * detailed fields are null unless the target's PrivacySetting.fullProfileVisibility
 * permits it for this viewer (see ProfileVisibilityService).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OtherProfileResponse {
    private String id;
    private String fullName;
    private DomainEnums.Gender gender;
    private int age;
    private DomainEnums.MaritalStatus maritalStatus;
    private String city;
    private String state;
    private String country;
    private String community;
    private String religion;
    private List<String> photoIds;

    private boolean emailVerified;
    private boolean phoneVerified;
    private boolean photoVerified;
    private DomainEnums.ProfileVerificationLevel verificationLevel;

    private boolean fullProfileVisible;
    private Integer heightCm;
    private String motherTongue;
    private String education;
    private String profession;
    /** Annual income {code, value} (money stage 3; a legacy bare number is read in the deployment currency). */
    private Money annualIncome;
    private String aboutMe;
    private DomainEnums.Diet diet;
    private String gothram;
    private String nakshatra;
    private DomainEnums.BodyType bodyType;
    private DomainEnums.FamilyType familyType;
    private DomainEnums.FamilyValues familyValues;
    private DomainEnums.ProfileCreatedBy createdBy;

    /**
     * Whom to call to be introduced to this customer. A customer's own phone number and email are never part of this
     * response: the managing agent carries every introduction. Null when the profile is the viewer's own or the customer has
     * no agent on record.
     */
    private ManagingAgent managingAgent;

    /** How to reach the agent who manages a profile (name is null when the agent has no profile of their own). */
    public record ManagingAgent(String agentUserId, String name, String phoneNumber, String email) {
    }
}
