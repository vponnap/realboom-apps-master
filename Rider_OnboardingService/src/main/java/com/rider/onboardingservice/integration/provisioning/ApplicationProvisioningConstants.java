package com.rider.onboardingservice.integration.provisioning;

import com.rider.onboardingservice.common.OnboardingCommonConstants;
import java.util.Map;
import java.util.Optional;

/**
 * Applicant types that are provisioned by finding or creating the person's single Rider_UAM account and granting it
 * access to a registered application, instead of always creating a new account.
 */
public final class ApplicationProvisioningConstants {

    public static final String MATRIMONY_MEMBER_TYPE = "MATRIMONY_MEMBER";
    /** The driver onboarding type (same value as {@code OnboardingDomainConstants.TYPE_DRIVER}). */
    public static final String DRIVER_TYPE = "DRIVER";
    /**
     * Agent-assisted registration: a form definition only, rendered by the matrimony agent's "Add customer" screen,
     * which posts to the matrimony API itself. Nobody submits to this type, so it is never provisioned from here.
     */
    public static final String MATRIMONY_AGENT_MEMBER_TYPE = "MATRIMONY_AGENT_MEMBER";
    /** The matrimony application's code in Rider_UAM's fixed application catalogue (the legacy MATRIMONY code is retired). */
    public static final String MATRIMONY_APPLICATION_CODE = "PASUPU_KUMKUMA_MATRIMONY_APP";

    /** The ride-hailing application's code in Rider_UAM's catalogue: what an approved driver is granted. */
    public static final String RIDER_APPLICATION_CODE = "BESTRIDE_RIDER_APP";
    /** UAM account type of a driver; also sent with the application grant so UAM keeps the account a driver. */
    public static final String UAM_DRIVER_USER_TYPE = "DRIVER";

    /** UAM account type used when a new account has to be created for an application member. */
    public static final String UAM_MEMBER_USER_TYPE = "CUSTOMER";

    /** Relative to the matrimony base URL, which ends at "/api"; the final URL is <base>/v1/internal/profiles. */
    public static final String MATRIMONY_PROFILE_PATH = "/v1/internal/profiles";

    /** Form answers copied into the matrimony profile, by the property names of its CreateProfileRequest. */
    public static final java.util.List<String> MATRIMONY_PROFILE_TEXT_KEYS = java.util.List.of(
            "fullName", "gender", "dateOfBirth", "maritalStatus", "community", "religion", "motherTongue", "education",
            "profession", "country", "state", "city", "aboutMe", "diet", "gothram", "nakshatra", "bodyType",
            "familyType", "familyValues", "createdBy");
    /** The form field holding the live selfie: its answer is the photo's document id in document storage. */
    public static final String MATRIMONY_SELFIE_KEY = "selfie";

    /** Whole-number answers, sent as numbers rather than text. */
    public static final java.util.List<String> MATRIMONY_PROFILE_NUMBER_KEYS = java.util.List.of("heightCm", "annualIncome");

    public static final String SERVICE_TOKEN_HEADER = OnboardingCommonConstants.SERVICE_TOKEN_HEADER;
    public static final String PROVISION_USER_PATH = "/internal/application-access/provision-user";
    /** UAM's read-only look-up of the account that already uses a phone number or an email (service token only). */
    public static final String ACCOUNT_LOOKUP_PATH = "/internal/application-access/accounts/lookup";
    /** Body field of UAM's provision-user request naming the organization the person is onboarded into (optional). */
    public static final String TENANT_ID_FIELD = "tenantId";

    /** Error code the matrimony API answers with when the member already has a profile. */
    public static final String PROFILE_ALREADY_EXISTS_CODE = "PROFILE_ALREADY_EXISTS";

    /**
     * The application each onboarding type belongs to. It decides which organizations an applicant may choose (UAM's
     * self-signup list for that application) and which application the approved account is granted.
     */
    private static final Map<String, String> APPLICATION_BY_TYPE = Map.of(
            MATRIMONY_MEMBER_TYPE, MATRIMONY_APPLICATION_CODE,
            DRIVER_TYPE, RIDER_APPLICATION_CODE);

    /**
     * Types whose account is created on the role path (UAM register with the type's own user type, then the profile in
     * the type's service) although they belong to an application; the application grant and the organization membership
     * are added afterwards. Every other mapped type is an application member, found or created by UAM's provision-user.
     */
    private static final java.util.Set<String> ROLE_PROVISIONED_TYPES = java.util.Set.of(DRIVER_TYPE);

    /** Types whose applicant messages use their own NMS events (prefix + the base event, e.g. MATRIMONY_ONBOARDING_APPROVED). */
    private static final Map<String, String> NOTIFICATION_EVENT_PREFIX_BY_TYPE = Map.of(
            MATRIMONY_MEMBER_TYPE, "MATRIMONY_");

    private ApplicationProvisioningConstants() {
    }

    /** The NMS event to send for this applicant type: the base event (e.g. ONBOARDING_APPROVED), or its type-specific variant. */
    public static String notificationEventFor(String typeCode, String baseEvent) {
        String prefix = typeCode == null ? null : NOTIFICATION_EVENT_PREFIX_BY_TYPE.get(typeCode);
        return prefix == null ? baseEvent : prefix + baseEvent;
    }

    /** The UAM application an onboarding type belongs to (organization choice, and the grant on approval), if any. */
    public static Optional<String> applicationCodeFor(String typeCode) {
        return Optional.ofNullable(typeCode).map(APPLICATION_BY_TYPE::get);
    }

    /**
     * The application an approved applicant of this type is provisioned into as an application member (UAM provision-user
     * finds or creates the account as a CUSTOMER), or empty for a type created on the role path (DRIVER) or with none.
     */
    public static Optional<String> memberApplicationCodeFor(String typeCode) {
        return applicationCodeFor(typeCode).filter(code -> !ROLE_PROVISIONED_TYPES.contains(typeCode));
    }

    /** True for a type that belongs to the ride-hailing application, i.e. whose applicant may join a franchise. */
    public static boolean isRiderApplicationType(String typeCode) {
        return applicationCodeFor(typeCode).filter(RIDER_APPLICATION_CODE::equals).isPresent();
    }
}
