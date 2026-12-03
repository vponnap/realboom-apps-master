package com.matrimonial.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * Sent by the onboarding service once an applicant is approved: the profile the applicant described, for the
 * account that onboarding just found or created in the identity service.
 */
@Data
public class InternalCreateProfileRequest {

    /** The identity-service (UAM) user id the profile belongs to. */
    @NotBlank
    private String userId;

    @NotNull
    @Valid
    private CreateProfileRequest profile;

    /** Optional referral or agent code the applicant gave; an unknown code is ignored, as at registration. */
    private String referralCode;

    /**
     * Optional franchise code the applicant typed at sign-up. It is looked up in Rider_UAM: an unknown code is rejected (400) so a
     * typo is noticed, and a known one makes the applicant a customer of that franchise.
     */
    @jakarta.validation.constraints.Size(max = 64)
    private String franchiseCode;

    /**
     * Optional Rider_DMS document ids of photos the applicant gave during onboarding (the live selfie). Each becomes one of
     * the profile's photos, already verified, without being uploaded again.
     */
    private java.util.List<String> photoDocumentIds;
}
