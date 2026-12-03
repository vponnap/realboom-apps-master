package com.rider.onboardingservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * How a public {@code MATRIMONY_MEMBER} sign-up is handled ({@code onboarding.self-registration.*}). Every value can change
 * without a code change.
 *
 * @param enabled                       false refuses new sign-ups and submissions (the kill switch)
 * @param requireEmailVerification      the applicant must have proved they control the email (a token from Rider_UAM)
 * @param reviewRequired                false approves a valid sign-up at once; true sends it to the review workflow. The value
 *                                      here wins over the onboarding type's own switch for this type
 * @param legacyEmailedPassword         true keeps the old behaviour: a temporary password is emailed with the approval.
 *                                      Off by default: the applicant sets their own password with an emailed one-time code
 * @param maxSubmissionsPerAddressPerHour most sign-ups one client address may start in an hour
 * @param deferDocumentFields           true does not demand required document fields (the live selfie) at submit: a public web
 *                                      sign-up has no account yet and so cannot upload one, and the member adds it after signing in.
 *                                      Set false when every client sends the documents with the sign-up
 * @param minimumAgeYears               youngest age (in years) a sign-up may have, checked on the date of birth before any
 *                                      account is created; 0 turns the check off. Matches the 18-year floor the matrimony API
 *                                      already uses for search preferences
 */
@ConfigurationProperties(prefix = "onboarding.self-registration")
public record SelfRegistrationProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean requireEmailVerification,
        @DefaultValue("false") boolean reviewRequired,
        @DefaultValue("false") boolean legacyEmailedPassword,
        @DefaultValue("10") @Min(1) @Max(1000) int maxSubmissionsPerAddressPerHour,
        @DefaultValue("true") boolean deferDocumentFields,
        @DefaultValue("18") @Min(0) @Max(120) int minimumAgeYears) {

    /** The built-in values. */
    public static SelfRegistrationProperties defaults() {
        return new SelfRegistrationProperties(true, true, false, false, 10, true, 18);
    }
}
