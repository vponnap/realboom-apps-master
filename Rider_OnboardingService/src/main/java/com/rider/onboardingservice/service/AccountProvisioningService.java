package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import com.railcab.phone.PhoneNumbers;
import com.rider.onboardingservice.integration.provisioning.ApplicationAccessProvisioningClient;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.integration.provisioning.DriverProfileDetails;
import com.rider.onboardingservice.integration.provisioning.DuplicateAccountException;
import com.rider.onboardingservice.integration.provisioning.MatrimonyProfileClient;
import com.rider.onboardingservice.integration.provisioning.ProfileCreationException;
import com.rider.onboardingservice.integration.provisioning.ProvisioningException;
import com.rider.onboardingservice.integration.franchise.FranchiseClientConstants;
import com.rider.onboardingservice.integration.franchise.FranchiseDriverClient;
import com.rider.onboardingservice.integration.provisioning.UserProvisioningClient;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Turns an approved onboarding submission into a real account: creates the Rider_UAM identity,
 * then the type-specific profile row (Rider_CustomerService for CUSTOMER, Rider_DispatchService
 * for DRIVER). Called from OnboardingSubmissionService at the exact moment a submission reaches
 * APPROVED -- whether that's immediate (a type with requiresReview=false, once required-field
 * validation passes) or after a human review decision comes back from Rider_WorkflowService.
 *
 * Reads answers by the exact field keys DefaultOnboardingDefinitions seeds for CUSTOMER/DRIVER
 * ("fullName", "mobile", "email", "vehicleType", "vehicleRegistrationNumber") -- an ops admin who
 * edits/republishes a schema and removes/renames one of these breaks provisioning for that type,
 * same tradeoff as any other schema-driven-but-backend-consumed contract in this service.
 */
@Service
@RequiredArgsConstructor
public class AccountProvisioningService {

    private final UserProvisioningClient client;
    private final ApplicationAccessProvisioningClient applicationAccess;
    private final MatrimonyProfileClient matrimonyProfiles;
    private final FranchiseDriverClient franchises;

    /** Optional (field-injected): the public sign-up rules; with them a new member's password is never emailed (unless legacy). */
    @Autowired(required = false)
    private SelfRegistrationGate selfRegistration;

    /** Optional (field-injected): holds the one-time password of a newly created account until the member is told. */
    @Autowired(required = false)
    private IssuedCredentials issuedCredentials;

    /** @return the new Rider_UAM user id. Throws ProvisioningException (never silently) if the
     *  account itself can't be created -- the caller is responsible for recording that as a
     *  failure rather than approving a submission with no real account behind it. */
    public String provision(String typeCode, Map<String, Object> answers) {
        return provision(typeCode, answers, null);
    }

    /** @param existingUserId the UAM user id already created for this submission by an earlier
     *  attempt whose profile step failed, or null. When present the UAM account is NOT created
     *  again (UAM would reject the duplicate); only the missing profile row is. */
    public String provision(String typeCode, Map<String, Object> answers, String existingUserId) {
        return provision(typeCode, answers, existingUserId, null);
    }

    /**
     * @param tenantId the organization the submission belongs to (its {@code tenantId}), or null. For an application member
     *                 (e.g. matrimony) and a driver, UAM makes the person a member of that organization; with none UAM keeps
     *                 its default. The legacy CUSTOMER registration has no organization concept, so it is not passed there.
     */
    public String provision(String typeCode, Map<String, Object> answers, String existingUserId, String tenantId) {
        return provision(typeCode, answers, existingUserId, tenantId, null);
    }

    /**
     * @param franchiseId the franchise of {@code tenantId} a driver submission places the driver in (checked when the
     *                    submission was created), or null for a company-run driver and every other type. After the
     *                    Dispatch profile the driver is made a DRIVER member of it at Rider_FranchiseService.
     */
    public String provision(String typeCode, Map<String, Object> answers, String existingUserId, String tenantId,
                            String franchiseId) {
        if (ApplicationProvisioningConstants.MATRIMONY_AGENT_MEMBER_TYPE.equals(typeCode)) {
            throw new ProvisioningException("Onboarding type " + typeCode
                    + " is a form definition for agents and is not provisioned from here.");
        }
        String name = str(answers, "fullName");
        String mobile = str(answers, "mobile");
        String email = str(answers, "email");

        if (mobile == null || mobile.isBlank()) {
            throw new ProvisioningException(
                    "Submission is missing a 'mobile' answer -- required to create the Rider_UAM account.");
        }

        // Downstream services take the E.164 form (+91XXXXXXXXXX); the submission's own answers keep what the applicant
        // entered untouched.
        mobile = toE164(mobile);

        String userId;
        if (existingUserId != null && !existingUserId.isBlank()) {
            userId = existingUserId;
        } else {
            Optional<String> applicationCode = ApplicationProvisioningConstants.memberApplicationCodeFor(typeCode);
            if (applicationCode.isPresent()) {
                // The person may already have an account from another application: reuse it and add the grant.
                var provisioned = applicationAccess.provisionUser(name, mobile, email,
                        ApplicationProvisioningConstants.UAM_MEMBER_USER_TYPE, applicationCode.get(), tenantId);
                userId = provisioned.userId();
                // A new account comes with a one-time password: hold it (in memory only) for the approval message,
                // which tells the member to sign in with this email and it. An existing account keeps its own.
                boolean passwordNeverEmailed = selfRegistration != null && selfRegistration.applies(typeCode)
                        && !selfRegistration.emailsTemporaryPassword();
                if (issuedCredentials != null && provisioned.temporaryPassword() != null && !passwordNeverEmailed) {
                    issuedCredentials.remember(userId, email, provisioned.temporaryPassword());
                }
            } else {
                userId = registerOrReuse(typeCode, name, mobile, email);
            }
        }

        // A role-path type that belongs to an application (DRIVER): the account exists now, so grant the application and
        // make the login a member of the submission's organization. Repeated on a retry (UAM's provision-user is idempotent).
        Optional<String> roleTypeApplication = ApplicationProvisioningConstants.memberApplicationCodeFor(typeCode).isEmpty()
                ? ApplicationProvisioningConstants.applicationCodeFor(typeCode) : Optional.empty();
        if (roleTypeApplication.isPresent()) {
            grantApplication(userId, typeCode, roleTypeApplication.get(), name, mobile, email, tenantId);
        }

        switch (typeCode) {
            case OnboardingDomainConstants.TYPE_CUSTOMER -> client.createCustomerProfile(userId, name, mobile, email, str(answers, "homeCity"));
            case OnboardingDomainConstants.TYPE_DRIVER -> client.createDriverProfile(userId, name, mobile, email,
                    str(answers, "vehicleType"), str(answers, "vehicleRegistrationNumber"), driverProfileDetails(answers), tenantId);
            case ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE -> matrimonyProfiles.createProfile(userId, answers);
            default -> {
                // Other onboarding types (if any get added later) have no downstream profile
                // service today -- the Rider_UAM account alone is the whole account for them.
            }
        }
        if (franchiseId != null && !franchiseId.isBlank() && ApplicationProvisioningConstants.isRiderApplicationType(typeCode)) {
            joinFranchise(userId, franchiseId.strip(), tenantId, name, mobile, email);
        }
        return userId;
    }

    /**
     * Grants the application to an account created on the role path and adds it to the organization. Any failure keeps the
     * account (a {@link ProfileCreationException} carrying its id), so the retry repeats only the missing steps.
     */
    private void grantApplication(String userId, String userType, String applicationCode, String name, String mobile,
                                  String email, String tenantId) {
        ApplicationAccessProvisioningClient.ProvisionedUser granted;
        try {
            granted = applicationAccess.provisionUser(name, mobile, email, userType, applicationCode, tenantId);
        } catch (ProvisioningException e) {
            throw new ProfileCreationException(userId, OnboardingConstants.MSG_APPLICATION_GRANT_FAILED + e.getMessage());
        }
        if (granted != null && granted.userId() != null && !granted.userId().equals(userId)) {
            // UAM matched the phone or email to a different account: never attach this approval to someone else's login.
            throw new ProfileCreationException(userId, OnboardingConstants.MSG_APPLICATION_GRANT_OTHER_ACCOUNT);
        }
    }

    /** Makes the approved driver a DRIVER member of the franchise (must not be lost: a failure fails the approval). */
    private void joinFranchise(String userId, String franchiseId, String tenantId, String name, String mobile, String email) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new ProfileCreationException(userId, FranchiseClientConstants.MSG_MEMBERSHIP_NO_ORGANIZATION);
        }
        franchises.addDriverMembership(tenantId.strip(), userId, franchiseId, name, mobile, email);
    }

    /**
     * Registers the account. When Rider_UAM says one already exists (the same person submitted twice, or was onboarded before),
     * the existing account is used instead of failing the approval, but only when it is certainly the same person's: it uses both
     * the phone number and the email of the submission, is active, and already holds the role of the type being onboarded. The
     * profile rows that follow are created idempotently, so reusing the account is safe. In every other case (only one identifier
     * matches, the account is inactive or has another role, or UAM cannot say) the approval stays refused with a message that
     * tells the reviewer what to resolve; an account is never attached to a person on a phone number alone.
     */
    private String registerOrReuse(String typeCode, String name, String mobile, String email) {
        try {
            return client.registerUamUser(name, mobile, email, typeCode);
        } catch (DuplicateAccountException duplicate) {
            UserProvisioningClient.UamAccount existing = client.lookupUamAccount(mobile, email).orElse(null);
            if (isSamePerson(existing, typeCode)) {
                return existing.userId();
            }
            throw new ProvisioningException(duplicate.getMessage() + " " + REVIEWER_HINT, duplicate);
        }
    }

    private static boolean isSamePerson(UserProvisioningClient.UamAccount account, String typeCode) {
        return account != null && account.userId() != null && account.mobileMatch() && account.emailMatch() && account.active()
                && typeCode != null && account.roles().contains(typeCode.toUpperCase(Locale.ROOT));
    }

    /** What the reviewer is told when an existing account cannot be reused on its own. */
    static final String REVIEWER_HINT = "An account already uses this phone number or email, but it is not clearly the same person's active "
            + "account for this role. Check the account in Access management (users), then approve again or reject this submission.";

    /**
     * The submission's mobile answer as E.164 ({@code +919876543210}), which is what UAM, Rider_CustomerService and
     * Rider_DispatchService take for a number of any country. A bare number is read as the default region's (Indian unless
     * configured otherwise). Anything that is not a valid phone number is rejected here with a clear message.
     */
    static String toE164(String mobile) {
        return PhoneNumbers.toE164(mobile).orElseThrow(() -> new ProvisioningException(
                "The 'mobile' answer is not a valid phone number; include the country code, e.g. +919876543210."));
    }

    /**
     * The date of birth and payout account of a driver's answers, so the profile shows what was registered. The payout account
     * is sent only when holder name, account number and IFSC were all answered; the bank name and the UPI id (lower-cased,
     * as Dispatch stores it) are optional.
     */
    private DriverProfileDetails driverProfileDetails(Map<String, Object> answers) {
        String holder = trimmed(answers, OnboardingConstants.ANSWER_ACCOUNT_HOLDER_NAME);
        String accountNumber = trimmed(answers, OnboardingConstants.ANSWER_ACCOUNT_NUMBER);
        String ifsc = trimmed(answers, OnboardingConstants.ANSWER_IFSC_CODE);
        String upiId = trimmed(answers, OnboardingConstants.ANSWER_UPI_ID);
        DriverProfileDetails.PayoutAccount payout = holder != null && accountNumber != null && ifsc != null
                ? new DriverProfileDetails.PayoutAccount(holder, accountNumber, ifsc.toUpperCase(Locale.ROOT),
                        trimmed(answers, OnboardingConstants.ANSWER_BANK_NAME),
                        upiId == null ? null : upiId.toLowerCase(Locale.ROOT))
                : null;
        return new DriverProfileDetails(trimmed(answers, OnboardingConstants.ANSWER_DATE_OF_BIRTH), payout);
    }

    /** The answer as trimmed text, or null when absent or blank. */
    private String trimmed(Map<String, Object> answers, String key) {
        String value = str(answers, key);
        return value == null || value.isBlank() ? null : value.strip();
    }

    private String str(Map<String, Object> answers, String key) {
        Object value = answers.get(key);
        return value != null ? String.valueOf(value) : null;
    }
}
