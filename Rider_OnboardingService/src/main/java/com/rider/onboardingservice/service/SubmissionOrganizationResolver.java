package com.rider.onboardingservice.service;

import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.integration.provisioning.SelfSignupOrganizationClient;
import com.rider.onboardingservice.integration.provisioning.SelfSignupOrganizationConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Decides which organization a public applicant's new submission belongs to. The applicant only ever names an
 * organization by its public code; the id stamped on the submission always comes from Rider_UAM, which applies the
 * eligibility rules (ACTIVE, subscribed to the application, open for self-signup). A raw tenant id is never read from
 * the public body.
 *
 * <p>Rules, for an onboarding type that maps to an application:
 * <ul>
 *   <li>code given: resolved through UAM; unknown or ineligible is a 400, a UAM outage is a 503;</li>
 *   <li>no code, and more than one organization is eligible: 400, the code is required;</li>
 *   <li>no code, and at most one is eligible: unchanged (no organization stamped, UAM uses its default).</li>
 * </ul>
 * A type with no application: a code is refused (400) and nothing is looked up.
 */
@Service
@RequiredArgsConstructor
public class SubmissionOrganizationResolver {

    private static final Pattern CODE = Pattern.compile("^[A-Za-z0-9_\\-]{1,"
            + SelfSignupOrganizationConstants.MAX_ORGANIZATION_CODE_LENGTH + "}$");

    private final SelfSignupOrganizationClient organizations;

    /**
     * @param typeCode         upper-case onboarding type
     * @param organizationCode the public code the applicant chose, or null/blank
     * @return the organization id to stamp on the submission, or null to leave it unset (default behaviour)
     */
    public String resolveTenantId(String typeCode, String organizationCode) {
        boolean given = organizationCode != null && !organizationCode.isBlank();
        Optional<String> application = ApplicationProvisioningConstants.applicationCodeFor(typeCode);
        if (application.isEmpty()) {
            if (given) {
                throw new OnboardingException(SelfSignupOrganizationConstants.MSG_CODE_NOT_SUPPORTED);
            }
            return null;
        }
        if (given) {
            return resolveCode(application.get(), organizationCode);
        }
        if (organizations.eligible(application.get()).size() > 1) {
            throw new OnboardingException(SelfSignupOrganizationConstants.MSG_CODE_REQUIRED);
        }
        return null;
    }

    /**
     * The organization whose franchises an applicant of an application type is offered, by the same rules as
     * {@link #resolveTenantId}, except that with no code and exactly one eligible organization that one is used (its id
     * comes from UAM's eligible list), so its franchises can be listed.
     *
     * @return the organization id, or null when the type has no application or no organization is eligible
     */
    public String resolveForFranchiseOptions(String typeCode, String organizationCode) {
        Optional<String> application = ApplicationProvisioningConstants.applicationCodeFor(typeCode);
        if (application.isEmpty()) {
            return resolveTenantId(typeCode, organizationCode);
        }
        if (organizationCode != null && !organizationCode.isBlank()) {
            return resolveCode(application.get(), organizationCode);
        }
        var eligible = organizations.eligible(application.get());
        if (eligible.size() > 1) {
            throw new OnboardingException(SelfSignupOrganizationConstants.MSG_CODE_REQUIRED);
        }
        return eligible.isEmpty() ? null : eligible.get(0).organizationId();
    }

    private String resolveCode(String applicationCode, String organizationCode) {
        String code = organizationCode.trim();
        if (!CODE.matcher(code).matches()) {
            throw new OnboardingException(SelfSignupOrganizationConstants.MSG_CODE_INVALID);
        }
        return organizations.resolve(applicationCode, code)
                .orElseThrow(() -> new OnboardingException(SelfSignupOrganizationConstants.MSG_CODE_NOT_ELIGIBLE))
                .organizationId();
    }
}
