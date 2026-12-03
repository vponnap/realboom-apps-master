package com.matrimonial.api.service.agent;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AgentAddCustomerRequest;
import com.matrimonial.api.dto.AgentCollectFeeRequest;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.FranchiseAlreadySetException;
import com.matrimonial.api.exception.InvalidFranchiseSelectionException;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.dto.AgentCustomerResponse;
import com.matrimonial.api.dto.AgentReferralResponse;
import com.matrimonial.api.dto.AgentResponse;
import com.matrimonial.api.dto.OnboardingFeeResponse;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.exception.AgentNotFoundException;
import com.matrimonial.api.exception.DuplicateEmailException;
import com.matrimonial.api.exception.InvalidPhoneNumberException;
import com.matrimonial.api.exception.PaymentModeRequiredException;
import com.railcab.phone.PhoneNumbers;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.identity.IssuedCredentials;
import com.matrimonial.api.service.identity.UamProvisioningClient;
import com.matrimonial.api.service.identity.UamUserMirror;
import com.matrimonial.api.service.onboarding.OnboardingRecordClient;
import com.matrimonial.api.service.payment.OfflinePaymentService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.dto.ActivateCustomerRequest;
import com.matrimonial.api.exception.ConsentRequiredException;
import com.matrimonial.api.exception.PaymentModeNotAllowedException;
import com.matrimonial.api.exception.PlanRequiredException;
import com.matrimonial.api.exception.SubscriptionPlanNotFoundException;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.service.ops.CustomerActivationService;
import com.matrimonial.api.service.ops.ProfileReviewService;
import com.matrimonial.api.service.wallet.OfflineCashLedgerService;
import com.matrimonial.api.util.InMemoryPaginator;
import com.matrimonial.api.service.franchise.CustomerAttributionWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Agents/associates. Their accounts (and sign-in) belong to Rider_UAM, where staff create them with the AGENT role and
 * access to this application; this service only knows what they do here. They bring customers in either by sharing their
 * referral code or by adding the customer and profile themselves, and earn credits for each referred customer once Ops
 * activates that customer - never at registration, since an unpaid sign-up has earned nobody anything.
 */
@Service
public class AgentService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final ReferralRepository referralRepository;
    private final ProfileService profileService;
    private final OfflinePaymentService offlinePaymentService;
    private final OperationalSettingsService operationalSettingsService;
    private final UamProvisioningClient uamProvisioning;
    private final UamUserMirror userMirror;
    private final SubscriptionPlanRepository planRepository;
    private final AgentOnboardingSettings onboardingSettings;
    private final CustomerActivationService activationService;
    private final OfflineCashLedgerService cashLedger;
    private final IssuedCredentials issuedCredentials;
    private final ProfileReviewService profileReviews;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final OnboardingRecordClient onboardingRecords;
    private final CustomerAssignmentService customerAssignments;
    private final CustomerConsentService customerConsents;
    private final com.matrimonial.api.service.engagement.CustomerAgentDirectory customerAgents;
    private final CustomerAttributionWriter attributions;

    public AgentService(UserRepository userRepository, ProfileRepository profileRepository,
                        ReferralRepository referralRepository, ProfileService profileService,
                        OfflinePaymentService offlinePaymentService, OperationalSettingsService operationalSettingsService,
                        UamProvisioningClient uamProvisioning, UamUserMirror userMirror,
                        SubscriptionPlanRepository planRepository, AgentOnboardingSettings onboardingSettings,
                        CustomerActivationService activationService, OfflineCashLedgerService cashLedger,
                        IssuedCredentials issuedCredentials, ProfileReviewService profileReviews,
                        com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility,
                        OnboardingRecordClient onboardingRecords, CustomerAssignmentService customerAssignments,
                        CustomerConsentService customerConsents,
                        com.matrimonial.api.service.engagement.CustomerAgentDirectory customerAgents) {
        this(userRepository, profileRepository, referralRepository, profileService, offlinePaymentService, operationalSettingsService,
                uamProvisioning, userMirror, planRepository, onboardingSettings, activationService, cashLedger, issuedCredentials,
                profileReviews, organizationVisibility, onboardingRecords, customerAssignments, customerConsents, customerAgents,
                CustomerAttributionWriter.NONE);
    }

    /** As above, telling the franchise service (the attribution owner) which agent brought each added customer in. */
    @Autowired
    public AgentService(UserRepository userRepository, ProfileRepository profileRepository,
                        ReferralRepository referralRepository, ProfileService profileService,
                        OfflinePaymentService offlinePaymentService, OperationalSettingsService operationalSettingsService,
                        UamProvisioningClient uamProvisioning, UamUserMirror userMirror,
                        SubscriptionPlanRepository planRepository, AgentOnboardingSettings onboardingSettings,
                        CustomerActivationService activationService, OfflineCashLedgerService cashLedger,
                        IssuedCredentials issuedCredentials, ProfileReviewService profileReviews,
                        com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility,
                        OnboardingRecordClient onboardingRecords, CustomerAssignmentService customerAssignments,
                        CustomerConsentService customerConsents,
                        com.matrimonial.api.service.engagement.CustomerAgentDirectory customerAgents,
                        CustomerAttributionWriter attributions) {
        this.attributions = attributions;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.referralRepository = referralRepository;
        this.profileService = profileService;
        this.offlinePaymentService = offlinePaymentService;
        this.operationalSettingsService = operationalSettingsService;
        this.uamProvisioning = uamProvisioning;
        this.userMirror = userMirror;
        this.planRepository = planRepository;
        this.onboardingSettings = onboardingSettings;
        this.activationService = activationService;
        this.cashLedger = cashLedger;
        this.issuedCredentials = issuedCredentials;
        this.profileReviews = profileReviews;
        this.organizationVisibility = organizationVisibility;
        this.onboardingRecords = onboardingRecords;
        this.customerAssignments = customerAssignments;
        this.customerConsents = customerConsents;
        this.customerAgents = customerAgents;
    }

    /** Agents who have signed in here at least once, with what they have brought in. */
    public Page<AgentResponse> listAgents(Pageable pageable) {
        List<AgentResponse> agents = userRepository.findByRole(DomainEnums.Role.AGENT).stream()
                .filter(agent -> organizationVisibility.callerCanSeeUser(agent.getId()))
                .map(this::toAgentResponse)
                .toList();
        return InMemoryPaginator.paginate(agents, pageable,
                Comparator.comparing(AgentResponse::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
    }

    public OnboardingFeeResponse onboardingFee() {
        List<OnboardingFeeResponse.PlanOption> plans = planRepository.findByActiveTrue().stream()
                .filter(this::planVisible)
                .sorted(Comparator.comparing(SubscriptionPlan::getPrice))
                .map(plan -> new OnboardingFeeResponse.PlanOption(plan.getId(), plan.getName(),
                        Money.ofNullable(plan.getPrice(), plan.getCurrency()), plan.getDurationDays()))
                .toList();
        List<String> modes = onboardingSettings.offlinePaymentModes().stream().map(Enum::name).sorted().toList();
        return new OnboardingFeeResponse(Money.ofNullable(operationalSettingsService.onboardingFeeAmount(),
                operationalSettingsService.onboardingFeeCurrency()), plans, modes, onboardingSettings.consentRequired(),
                onboardingSettings.planRequired(), onboardingSettings.approvalRequired());
    }

    public AgentResponse getMe(String agentUserId) {
        return toAgentResponse(findAgentOrThrow(agentUserId));
    }

    public Page<AgentReferralResponse> listMyReferrals(String agentUserId, Pageable pageable) {
        List<AgentReferralResponse> referrals = referralRepository.findByAgentUserId(agentUserId).stream()
                .map(this::toReferralResponse)
                .toList();
        return InMemoryPaginator.paginate(referrals, pageable,
                Comparator.comparing(AgentReferralResponse::getCreatedAt).reversed());
    }

    /**
     * The agent registers the customer and their profile in one go. The customer's account is created in the identity
     * service (the customer signs in there with a one-time code) and stays PENDING_ACTIVATION here, so it goes through
     * the same pay-then-activate step as a self-registered customer.
     *
     * <p>Who may call this is decided by the gateway privilege on the endpoint (granted to roles, for example by
     * department), not by a role name here: any signed-in staff member who passes it can add a customer, and the
     * referral and the collected fee are attributed to them. The amount is the chosen plan's price (or the configured
     * onboarding fee), and the agent must consent that they collected it. By default that consent activates the customer
     * at once; with {@code app.agent-onboarding.approval-required} the customer waits for Ops like a self-registered one.
     */
    public AgentCustomerResponse addCustomer(String agentUserId, AgentAddCustomerRequest request) {
        return addCustomer(agentUserId, null, request);
    }

    /** As {@link #addCustomer(String, AgentAddCustomerRequest)}, also making the customer a member of {@code tenantId}, the adding staff member's organization. */
    public AgentCustomerResponse addCustomer(String agentUserId, String tenantId, AgentAddCustomerRequest request) {
        User agent = findCallerOrThrow(agentUserId);
        // Checked before anything is created: a collected fee needs its mode, or the payment could not be recorded.
        if (request.isFeeCollected()) {
            validateCollection(request.getPaymentMode(), request.isConsentCollected());
        }
        SubscriptionPlan plan = resolvePlan(request.getPlanId(), request.isFeeCollected());
        // Checked before anything is created: a franchise person must say which of their franchises the customer belongs to.
        String franchiseId = resolveFranchise(request.getFranchiseId());
        String email = request.getEmail().trim().toLowerCase();
        // The identity service takes the number in E.164; a bare number is read in the default region.
        String mobile = PhoneNumbers.toE164(request.getMobile()).orElseThrow(InvalidPhoneNumberException::new);
        // The same mobile twice in one organization is the same person registered twice (possibly by two agents): refused before any
        // account is created. The same person in another organization is allowed.
        if (userRepository.findByPhoneNumber(mobile).stream()
                .anyMatch(existing -> java.util.Objects.equals(blankToNull(existing.getTenantId()), blankToNull(tenantId)))) {
            throw new com.matrimonial.api.exception.DuplicateMobileException();
        }
        UamProvisioningClient.ProvisionedUser account = uamProvisioning.provisionCustomer(
                request.getProfile().getFullName(), mobile, email, tenantId, request.getApplicationCode());
        String customerId = account.userId();
        if (account.created() && account.temporaryPassword() != null) {
            // Held in memory until the activation message tells the customer how to sign in.
            issuedCredentials.remember(customerId, email, account.temporaryPassword());
        }
        if (profileRepository.findByUserId(customerId).isPresent()) {
            throw new DuplicateEmailException(email);
        }
        if (!userMirror.ensureCustomer(customerId, email, tenantId)) {
            throw new IllegalStateException("The customer's record could not be created");
        }
        User customer = userRepository.findById(customerId).orElseThrow(AgentNotFoundException::new);
        tagFranchise(customer, franchiseId);
        // Read for the attribution before the phone number is saved, which hands back a new copy of the record.
        String attributedTenant = tenantId != null ? tenantId : customer.getTenantId();
        String attributedFranchise = customer.getFranchiseId();
        // The consent code is texted to this number, so it is stored on the account the agent just created.
        if (customer.getPhoneNumber() == null || customer.getPhoneNumber().isBlank()) {
            customer.setPhoneNumber(mobile);
            customer.setUpdatedAt(Instant.now());
            customer = userRepository.save(customer);
        }

        referralRepository.save(Referral.builder()
                .code(AgentCodes.codeFor(agent))
                .agentUserId(agentUserId)
                .referredUserId(customerId)
                .createdAt(Instant.now())
                .build());
        customerAssignments.assignOnboarded(tenantId, customerId, agentUserId, franchiseId);
        // The franchise service owns attribution: it pays this agent the AGENT share of the customer's later sales. Best effort.
        attributions.agentAddedCustomer(attributedTenant, customerId, attributedFranchise, agentUserId);

        ProfileResponse profile = profileService.createProfile(customerId, request.getProfile());
        // The agent vouches for the customer, so the profile is live at once unless the deployment wants a moderator to
        // look at agent-added profiles too (self-registered ones always go through review).
        if (!onboardingSettings.profileReviewRequired() && profile.getReviewStatus() == DomainEnums.ReviewStatus.PENDING_REVIEW) {
            ReviewDecisionRequest approval = new ReviewDecisionRequest();
            approval.setNotes("Added by an agent; no moderator review required");
            profileReviews.approve(agentUserId, profile.getId(), approval);
        }

        // The fee is whatever Ops configured - never a number from the client - and is recorded as collected
        // offline, to be settled when Ops confirms the money and activates the account.
        BigDecimal fee = feeOf(plan);
        String currency = currencyOf(plan);
        boolean recorded = request.isFeeCollected() && fee.signum() > 0;
        if (recorded) {
            recordFeeAndActivate(agentUserId, customerId, profile.getId(), fee, currency, request.getPaymentMode(),
                    consentNote(request, plan), plan);
            customer = userRepository.findById(customerId).orElse(customer);
        }
        // The customer exists; keep a copy of the signup with the other onboardings. In the background and best effort:
        // it never delays or fails this request (see OnboardingRecordClient).
        onboardingRecords.recordAgentSignup(customerId, tenantId, email, mobile, request.getProfile());
        return AgentCustomerResponse.builder()
                .feeRecorded(recorded ? Money.ofNullable(fee, currency) : null)
                .userId(customerId)
                .email(customer.getEmail())
                .profileId(profile.getId())
                .accountStatus(customer.getAccountStatus())
                .build();
    }

    /**
     * The agent collects the fee later from a customer they added who is still awaiting payment. Same rules as adding a
     * customer with the fee collected: the amount follows the plan, the mode must be one the deployment allows, and the
     * agent must consent; the customer is activated at once unless the deployment asks Ops to confirm first. Only the
     * agent who added the customer can do this (anyone else sees "customer not found").
     */
    public AgentCustomerResponse collectFee(String agentUserId, String customerUserId, AgentCollectFeeRequest request) {
        findCallerOrThrow(agentUserId);
        boolean own = customerAgents.agentUserIdOf(customerUserId).filter(agentUserId::equals).isPresent();
        if (!own) {
            throw new CustomerNotFoundException();
        }
        User customer = userRepository.findById(customerUserId).orElseThrow(CustomerNotFoundException::new);
        if (customer.getAccountStatus() != DomainEnums.AccountStatus.PENDING_ACTIVATION) {
            throw new InvalidCustomerActivationException("Only a customer awaiting payment can have a fee collected");
        }
        Profile profile = profileRepository.findByUserId(customerUserId).orElseThrow(CustomerNotFoundException::new);
        validateCollection(request.getPaymentMode(), request.isConsentCollected());
        SubscriptionPlan plan = resolvePlan(request.getPlanId(), true);
        BigDecimal fee = feeOf(plan);
        if (fee.signum() <= 0) {
            throw new InvalidCustomerActivationException("There is no fee to collect for this customer");
        }
        if (offlinePaymentService.findCollected(profile.getId()).isPresent()) {
            throw new InvalidCustomerActivationException("A fee is already recorded for this customer and waits for Ops to confirm it");
        }
        String currency = currencyOf(plan);
        recordFeeAndActivate(agentUserId, customerUserId, profile.getId(), fee, currency, request.getPaymentMode(),
                consentNote(request.getPaymentReference(), request.isConsentCollected(), plan), plan);
        User after = userRepository.findById(customerUserId).orElse(customer);
        return AgentCustomerResponse.builder()
                .feeRecorded(Money.ofNullable(fee, currency))
                .userId(customerUserId)
                .email(after.getEmail())
                .profileId(profile.getId())
                .accountStatus(after.getAccountStatus())
                .build();
    }

    /** The mode must be given and allowed here, and the agent must consent when the deployment asks for it. */
    private void validateCollection(DomainEnums.OfflinePaymentMode mode, boolean consent) {
        if (mode == null) {
            throw new PaymentModeRequiredException();
        }
        if (!onboardingSettings.offlinePaymentModes().contains(mode)) {
            throw new PaymentModeNotAllowedException();
        }
        if (onboardingSettings.consentRequired() && !consent) {
            throw new ConsentRequiredException();
        }
    }

    private BigDecimal feeOf(SubscriptionPlan plan) {
        return plan != null ? plan.getPrice() : operationalSettingsService.onboardingFeeAmount();
    }

    private String currencyOf(SubscriptionPlan plan) {
        return plan != null ? plan.getCurrency() : operationalSettingsService.onboardingFeeCurrency();
    }

    /**
     * Records the collected fee (and the cash the agent now holds in the wallet ledger), then activates the customer
     * straight away unless the deployment asks Ops to confirm the money first.
     */
    private void recordFeeAndActivate(String agentUserId, String customerId, String profileId, BigDecimal fee, String currency,
                                      DomainEnums.OfflinePaymentMode mode, String note, SubscriptionPlan plan) {
        offlinePaymentService.recordCollected(profileId, agentUserId, fee, currency, mode, note);
        cashLedger.recordCollection(agentUserId, profileId, Money.of(fee, currency), com.matrimonial.api.service.wallet.OfflineCashLedgerService.collectionNote(mode, agentUserId));
        // With customer consent required the account waits: the customer's consent comes after it exists, then activation.
        if (!onboardingSettings.approvalRequired() && !customerConsents.activationNeedsConsent()) {
            activateOnConsent(agentUserId, customerId, fee, plan);
        }
    }

    /** The signed-in caller's own record (created from their token at sign-in); no role is required here. */
    /**
     * The franchise a customer added now belongs to, taken only from the caller's own token: null for a caller in no franchise
     * (any franchiseId in the request is ignored), the only one for a caller in a single franchise, and for a caller in several
     * the one the request names. A franchiseId that is not one of the caller's is rejected.
     */
    private String resolveFranchise(String requested) {
        List<String> franchises = organizationVisibility.callerFranchises();
        if (franchises.isEmpty()) {
            return null;
        }
        String chosen = requested == null || requested.isBlank() ? null : requested.trim();
        if (chosen == null) {
            if (franchises.size() == 1) {
                return franchises.get(0);
            }
            throw new InvalidFranchiseSelectionException();
        }
        if (!franchises.contains(chosen)) {
            throw new InvalidFranchiseSelectionException();
        }
        return chosen;
    }

    /** Puts the customer in the franchise; a customer who already belongs to a different one is never moved. */
    private void tagFranchise(User customer, String franchiseId) {
        if (franchiseId == null || franchiseId.equals(customer.getFranchiseId())) {
            return;
        }
        if (customer.getFranchiseId() != null) {
            throw new FranchiseAlreadySetException();
        }
        customer.setFranchiseId(franchiseId);
        customer.setUpdatedAt(Instant.now());
        userRepository.save(customer);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private User findCallerOrThrow(String userId) {
        return userRepository.findById(userId).orElseThrow(AgentNotFoundException::new);
    }

    /** A plan is offered when it is shared or belongs to the caller's organization. */
    private boolean planVisible(SubscriptionPlan plan) {
        return plan.getTenantId() == null || organizationVisibility.callerCanSeeTenant(plan.getTenantId());
    }

    /** The plan the customer chose, if any; a deployment may insist on one so the amount always follows a plan. */
    private SubscriptionPlan resolvePlan(String planId, boolean feeCollected) {
        if (planId == null || planId.isBlank()) {
            if (feeCollected && onboardingSettings.planRequired()) {
                throw new PlanRequiredException();
            }
            return null;
        }
        return planRepository.findById(planId).filter(SubscriptionPlan::isActive).filter(this::planVisible)
                .orElseThrow(SubscriptionPlanNotFoundException::new);
    }

    /** What is stored with the payment: the agent's reference, the plan and that consent was given. */
    private static String consentNote(AgentAddCustomerRequest request, SubscriptionPlan plan) {
        return consentNote(request.getPaymentReference(), request.isConsentCollected(), plan);
    }

    private static String consentNote(String paymentReference, boolean consentCollected, SubscriptionPlan plan) {
        String reference = paymentReference == null ? "" : paymentReference.trim();
        String planPart = plan == null ? "" : "plan " + plan.getName();
        String consent = consentCollected ? "agent consent given" : "";
        return java.util.stream.Stream.of(reference, planPart, consent).filter(part -> !part.isEmpty())
                .collect(java.util.stream.Collectors.joining(" - "));
    }

    /** No approval step: the agent's consent that the money was collected settles the payment and activates the customer. */
    private void activateOnConsent(String agentUserId, String customerId, BigDecimal fee, SubscriptionPlan plan) {
        ActivateCustomerRequest activation = new ActivateCustomerRequest();
        activation.setPaymentReference("Collected by the adding agent; consent recorded, no approval required");
        activation.setAmountReceived(Money.ofNullable(fee, currencyOf(plan)));
        activation.setPlanId(plan == null ? null : plan.getId());
        activationService.activate(agentUserId, customerId, activation);
    }

    private User findAgentOrThrow(String userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getRoles().contains(DomainEnums.Role.AGENT))
                .orElseThrow(AgentNotFoundException::new);
    }

    private AgentResponse toAgentResponse(User agent) {
        List<Referral> referrals = referralRepository.findByAgentUserId(agent.getId());
        List<Referral> rewarded = referrals.stream().filter(r -> r.getRewardCredits() != null).toList();
        return AgentResponse.builder()
                .userId(agent.getId())
                .email(agent.getEmail())
                .accountStatus(agent.getAccountStatus())
                .referralCode(AgentCodes.codeFor(agent))
                .totalReferrals(referrals.size())
                .rewardedReferrals(rewarded.size())
                .totalCreditsEarned(rewarded.stream().mapToInt(Referral::getRewardCredits).sum())
                .createdAt(agent.getCreatedAt())
                .build();
    }

    private AgentReferralResponse toReferralResponse(Referral referral) {
        Optional<User> customer = userRepository.findById(referral.getReferredUserId());
        Optional<Profile> profile = profileRepository.findByUserId(referral.getReferredUserId());
        return AgentReferralResponse.builder()
                .referredUserId(referral.getReferredUserId())
                .profileId(profile.map(Profile::getId).orElse(null))
                .email(customer.map(User::getEmail).orElse(null))
                .fullName(profile.map(Profile::getFullName).orElse(null))
                .accountStatus(customer.map(User::getAccountStatus).orElse(null))
                .rewardCredits(referral.getRewardCredits())
                .createdAt(referral.getCreatedAt())
                .build();
    }
}
