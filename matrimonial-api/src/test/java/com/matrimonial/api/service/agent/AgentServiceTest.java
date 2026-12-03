package com.matrimonial.api.service.agent;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AgentAddCustomerRequest;
import com.matrimonial.api.dto.AgentCollectFeeRequest;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.dto.AgentCustomerResponse;
import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.exception.AgentNotFoundException;
import com.matrimonial.api.exception.DuplicateEmailException;
import com.matrimonial.api.exception.InvalidPhoneNumberException;
import com.matrimonial.api.exception.PaymentModeRequiredException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.identity.IssuedCredentials;
import com.matrimonial.api.service.ops.ProfileReviewService;
import com.matrimonial.api.service.identity.UamProvisioningClient;
import com.matrimonial.api.service.identity.UamUserMirror;
import com.matrimonial.api.service.payment.OfflinePaymentService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.config.AgentOnboardingProperties;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.dto.ActivateCustomerRequest;
import com.matrimonial.api.exception.ConsentRequiredException;
import com.matrimonial.api.exception.PaymentModeNotAllowedException;
import com.matrimonial.api.exception.PlanRequiredException;
import com.matrimonial.api.exception.SubscriptionPlanNotFoundException;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import com.matrimonial.api.service.ops.CustomerActivationService;
import com.matrimonial.api.service.wallet.OfflineCashLedgerService;
import com.matrimonial.api.domain.PaymentTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An agent adding a customer: the account is made in UAM, the profile and the collected fee are filed here. */
class AgentServiceTest {
    private static final String AGENT_ID = "agent-1";
    private static final String CUSTOMER_ID = "customer-1";

    private UserRepository users;
    private ProfileRepository profiles;
    private ReferralRepository referrals;
    private ProfileService profileService;
    private OfflinePaymentService offlinePayments;
    private OperationalSettingsService settings;
    private UamProvisioningClient uam;
    private UamUserMirror mirror;
    private SubscriptionPlanRepository plans;
    private AgentOnboardingProperties onboarding;
    private CustomerActivationService activation;
    private OfflineCashLedgerService cashLedger;
    private IssuedCredentials issuedCredentials;
    private ProfileReviewService profileReviews;
    private com.matrimonial.api.service.onboarding.OnboardingRecordClient onboardingRecords;
    private com.matrimonial.api.service.identity.OrganizationVisibility visibility;
    private AgentService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        // A repository hands back what it saved (the service keeps working on the returned copy).
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        profiles = mock(ProfileRepository.class);
        referrals = mock(ReferralRepository.class);
        profileService = mock(ProfileService.class);
        offlinePayments = mock(OfflinePaymentService.class);
        settings = mock(OperationalSettingsService.class);
        uam = mock(UamProvisioningClient.class);
        mirror = mock(UamUserMirror.class);
        plans = mock(SubscriptionPlanRepository.class);
        onboarding = new AgentOnboardingProperties();
        activation = mock(CustomerActivationService.class);
        cashLedger = mock(OfflineCashLedgerService.class);
        issuedCredentials = mock(IssuedCredentials.class);
        profileReviews = mock(ProfileReviewService.class);
        onboardingRecords = mock(com.matrimonial.api.service.onboarding.OnboardingRecordClient.class);
        visibility = com.matrimonial.api.service.identity.AllowAllOrganizations.visibility();
        service = new AgentService(users, profiles, referrals, profileService, offlinePayments, settings, uam, mirror, plans, new AgentOnboardingSettings(onboarding), activation, cashLedger, issuedCredentials, profileReviews, visibility, onboardingRecords,
                mock(CustomerAssignmentService.class), mock(CustomerConsentService.class),
                new com.matrimonial.api.service.engagement.CustomerAgentDirectory(referrals,
                        mock(com.matrimonial.api.repository.CustomerAgentAssignmentRepository.class), users));

        when(users.findById(AGENT_ID)).thenReturn(Optional.of(
                User.builder().id(AGENT_ID).email("agent@example.com").roles(List.of(DomainEnums.Role.AGENT)).build()));
        when(users.findById(CUSTOMER_ID)).thenReturn(Optional.of(User.builder().id(CUSTOMER_ID).email("asha@example.com")
                .roles(List.of(DomainEnums.Role.CUSTOMER)).accountStatus(DomainEnums.AccountStatus.PENDING_ACTIVATION).build()));
        when(uam.provisionCustomer("Asha Rao", "+919876543210", "asha@example.com", null, null))
                .thenReturn(new UamProvisioningClient.ProvisionedUser(CUSTOMER_ID, true));
        when(profiles.findByUserId(CUSTOMER_ID)).thenReturn(Optional.empty());
        when(mirror.ensureCustomer(org.mockito.ArgumentMatchers.eq(CUSTOMER_ID), org.mockito.ArgumentMatchers.eq("asha@example.com"), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        when(profileService.createProfile(eq(CUSTOMER_ID), any())).thenReturn(ProfileResponse.builder().id("profile-1").build());
        when(settings.onboardingFeeAmount()).thenReturn(new BigDecimal("1500"));
        when(settings.onboardingFeeCurrency()).thenReturn("INR");
        when(offlinePayments.recordCollected(any(), any(), any(), any(), any(), any()))
                .thenReturn(PaymentTransaction.builder().gatewayReference("CASH - R-1 - collected by agent").build());
    }

    @Test
    void addsTheCustomerThroughUamAndRecordsTheReferralAndTheFee() {
        AgentAddCustomerRequest request = request(true);

        AgentCustomerResponse response = service.addCustomer(AGENT_ID, request);

        assertThat(response.getUserId()).isEqualTo(CUSTOMER_ID);
        assertThat(response.getProfileId()).isEqualTo("profile-1");
        assertThat(response.getFeeRecorded().value()).isEqualByComparingTo("1500");
        ArgumentCaptor<Referral> referral = ArgumentCaptor.forClass(Referral.class);
        verify(referrals).save(referral.capture());
        assertThat(referral.getValue().getAgentUserId()).isEqualTo(AGENT_ID);
        assertThat(referral.getValue().getReferredUserId()).isEqualTo(CUSTOMER_ID);
        verify(offlinePayments).recordCollected(eq("profile-1"), eq(AGENT_ID), eq(new BigDecimal("1500")), eq("INR"),
                eq(DomainEnums.OfflinePaymentMode.CASH), any());
        verify(cashLedger).recordCollection(eq(AGENT_ID), eq("profile-1"), eq(Money.of(new BigDecimal("1500"), "INR")), any());
        // A copy of the signup goes to the onboarding service with the normalised contact details and the profile.
        verify(onboardingRecords).recordAgentSignup(CUSTOMER_ID, null, "asha@example.com", "+919876543210", request.getProfile());
    }

    @Test
    void theSignupCopyIsRecordedForTheAgentsOrganization() {
        when(uam.provisionCustomer("Asha Rao", "+919876543210", "asha@example.com", "org-a", null))
                .thenReturn(new UamProvisioningClient.ProvisionedUser(CUSTOMER_ID, true));

        service.addCustomer(AGENT_ID, "org-a", request(false));

        verify(onboardingRecords).recordAgentSignup(eq(CUSTOMER_ID), eq("org-a"), eq("asha@example.com"), eq("+919876543210"), any());
    }

    @Test
    void theFranchiseServiceIsToldWhichAgentAndFranchiseBroughtTheCustomerIn() {
        com.matrimonial.api.service.franchise.CustomerAttributionWriter attributions =
                mock(com.matrimonial.api.service.franchise.CustomerAttributionWriter.class);
        service = new AgentService(users, profiles, referrals, profileService, offlinePayments, settings, uam, mirror, plans,
                new AgentOnboardingSettings(onboarding), activation, cashLedger, issuedCredentials, profileReviews, visibility,
                onboardingRecords, mock(CustomerAssignmentService.class), mock(CustomerConsentService.class),
                new com.matrimonial.api.service.engagement.CustomerAgentDirectory(referrals,
                        mock(com.matrimonial.api.repository.CustomerAgentAssignmentRepository.class), users), attributions);
        when(visibility.callerFranchises()).thenReturn(List.of("fr-1"));
        when(uam.provisionCustomer("Asha Rao", "+919876543210", "asha@example.com", "org-a", null))
                .thenReturn(new UamProvisioningClient.ProvisionedUser(CUSTOMER_ID, true));

        service.addCustomer(AGENT_ID, "org-a", request(false));

        verify(attributions).agentAddedCustomer("org-a", CUSTOMER_ID, "fr-1", AGENT_ID);
    }


    private User customerRecord() {
        return users.findById(CUSTOMER_ID).orElseThrow();
    }

    @Test
    void aCallerInOneFranchiseAddsTheCustomerToIt() {
        when(visibility.callerFranchises()).thenReturn(List.of("fr-1"));

        service.addCustomer(AGENT_ID, request(false));

        assertThat(customerRecord().getFranchiseId()).isEqualTo("fr-1");
        User saved = customerRecord();
        verify(users, org.mockito.Mockito.atLeastOnce()).save(saved);
    }

    @Test
    void aCallerInOneFranchiseCannotNameAnotherOne() {
        when(visibility.callerFranchises()).thenReturn(List.of("fr-1"));
        AgentAddCustomerRequest request = request(false);
        request.setFranchiseId("fr-9");

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request))
                .isInstanceOf(com.matrimonial.api.exception.InvalidFranchiseSelectionException.class);
        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());
    }

    @Test
    void aCallerInSeveralFranchisesMustChooseOneOfTheirs() {
        when(visibility.callerFranchises()).thenReturn(List.of("fr-1", "fr-2"));

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request(false)))
                .isInstanceOf(com.matrimonial.api.exception.InvalidFranchiseSelectionException.class);
        AgentAddCustomerRequest outsider = request(false);
        outsider.setFranchiseId("fr-3");
        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, outsider))
                .isInstanceOf(com.matrimonial.api.exception.InvalidFranchiseSelectionException.class);
        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());

        AgentAddCustomerRequest chosen = request(false);
        chosen.setFranchiseId(" fr-2 ");
        service.addCustomer(AGENT_ID, chosen);
        assertThat(customerRecord().getFranchiseId()).isEqualTo("fr-2");
    }

    @Test
    void aCallerInNoFranchiseLeavesTheCustomerUntaggedAndTheRequestedFranchiseIsIgnored() {
        AgentAddCustomerRequest request = request(false);
        request.setFranchiseId("fr-1");

        service.addCustomer(AGENT_ID, request);

        assertThat(customerRecord().getFranchiseId()).isNull();
        // The record is saved only for the phone number the consent code goes to, never with a franchise.
        verify(users, never()).save(org.mockito.ArgumentMatchers.argThat(u -> u.getFranchiseId() != null));
    }

    @Test
    void anExistingCustomerOfAnotherFranchiseIsNeverMoved() {
        when(visibility.callerFranchises()).thenReturn(List.of("fr-1"));
        customerRecord().setFranchiseId("fr-2");

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request(false)))
                .isInstanceOf(com.matrimonial.api.exception.FranchiseAlreadySetException.class);
        assertThat(customerRecord().getFranchiseId()).isEqualTo("fr-2");
        verify(referrals, never()).save(any());
    }

    @Test
    void byDefaultTheAgentsConsentActivatesTheCustomerWithNoApprovalStep() {
        service.addCustomer(AGENT_ID, request(true));

        ArgumentCaptor<ActivateCustomerRequest> activate = ArgumentCaptor.forClass(ActivateCustomerRequest.class);
        verify(activation).activate(eq(AGENT_ID), eq(CUSTOMER_ID), activate.capture());
        assertThat(activate.getValue().getAmountReceived().value()).isEqualByComparingTo("1500");
    }

    @Test
    void whenApprovalIsRequiredTheCustomerWaitsForOpsAndIsNotActivated() {
        onboarding.setApprovalRequired(true);

        service.addCustomer(AGENT_ID, request(true));

        verify(activation, never()).activate(any(), any(), any());
        verify(offlinePayments).recordCollected(any(), any(), any(), any(), any(), any());
    }

    @Test
    void theScreenIsToldThePlansTheAllowedModesAndThePolicy() {
        when(plans.findByActiveTrue()).thenReturn(List.of(
                SubscriptionPlan.builder().id("b").name("Gold").price(new BigDecimal("4999")).currency("INR").durationDays(365).active(true).build(),
                SubscriptionPlan.builder().id("a").name("Silver").price(new BigDecimal("1999")).currency("INR").durationDays(180).active(true).build()));

        var response = service.onboardingFee();

        assertThat(response.getPlans()).extracting(p -> p.name()).containsExactly("Silver", "Gold");
        assertThat(response.getPaymentModes()).containsExactly("CASH");
        assertThat(response.isConsentRequired()).isTrue();
        assertThat(response.isApprovalRequired()).isFalse();
        assertThat(response.getAmount().value()).isEqualByComparingTo("1500");
    }

    @Test
    void theAmountFollowsTheChosenPlan() {
        when(plans.findById("plan-gold")).thenReturn(Optional.of(SubscriptionPlan.builder().id("plan-gold").name("Gold")
                .price(new BigDecimal("4999")).currency("INR").active(true).build()));
        AgentAddCustomerRequest request = request(true);
        request.setPlanId("plan-gold");

        AgentCustomerResponse response = service.addCustomer(AGENT_ID, request);

        assertThat(response.getFeeRecorded().value()).isEqualByComparingTo("4999");
        verify(offlinePayments).recordCollected(eq("profile-1"), eq(AGENT_ID), eq(new BigDecimal("4999")), eq("INR"),
                eq(DomainEnums.OfflinePaymentMode.CASH), org.mockito.ArgumentMatchers.contains("plan Gold"));
    }

    @Test
    void anUnknownOrInactivePlanIsRefusedBeforeAnythingIsCreated() {
        when(plans.findById("old")).thenReturn(Optional.of(SubscriptionPlan.builder().id("old").name("Old")
                .price(BigDecimal.TEN).currency("INR").active(false).build()));
        AgentAddCustomerRequest request = request(true);
        request.setPlanId("old");

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request)).isInstanceOf(SubscriptionPlanNotFoundException.class);
        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());
    }

    @Test
    void aDeploymentMayInsistOnAPlan() {
        onboarding.setPlanRequired(true);

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request(true))).isInstanceOf(PlanRequiredException.class);
        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());
    }

    @Test
    void aCollectedFeeNeedsTheAgentsConsent() {
        AgentAddCustomerRequest request = request(true);
        request.setConsentCollected(false);

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request)).isInstanceOf(ConsentRequiredException.class);
        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());
    }

    @Test
    void onlyTheConfiguredOfflineModesAreAccepted() {
        AgentAddCustomerRequest request = request(true);
        request.setPaymentMode(DomainEnums.OfflinePaymentMode.UPI);

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request)).isInstanceOf(PaymentModeNotAllowedException.class);

        onboarding.setOfflinePaymentModes(java.util.EnumSet.of(DomainEnums.OfflinePaymentMode.CASH, DomainEnums.OfflinePaymentMode.UPI));
        assertThat(service.addCustomer(AGENT_ID, request).getUserId()).isEqualTo(CUSTOMER_ID);
    }

    @Test
    void noFeeIsRecordedUnlessTheAgentSaysItWasCollected() {
        AgentCustomerResponse response = service.addCustomer(AGENT_ID, request(false));

        assertThat(response.getFeeRecorded()).isNull();
        verify(offlinePayments, never()).recordCollected(any(), any(), any(), any(), any(), any());
        verify(cashLedger, never()).recordCollection(any(), any(), any(), any());
        verify(activation, never()).activate(any(), any(), any());
    }

    @Test
    void aPersonWhoAlreadyHasAProfileIsNotAddedAgain() {
        when(profiles.findByUserId(CUSTOMER_ID)).thenReturn(Optional.of(Profile.builder().id("existing").build()));

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request(false))).isInstanceOf(DuplicateEmailException.class);

        verify(profileService, never()).createProfile(any(), any());
        verify(referrals, never()).save(any());
        verify(onboardingRecords, never()).recordAgentSignup(any(), any(), any(), any(), any());
    }

    @Test
    void anyStaffMemberWhoPassedTheGatewayPrivilegeCanAddCustomers() {
        // Access is the endpoint's privilege (granted to roles, e.g. by department), not an AGENT role check here.
        when(users.findById("ops-1")).thenReturn(Optional.of(
                User.builder().id("ops-1").email("ops@example.com").roles(List.of(DomainEnums.Role.OPS)).build()));

        assertThat(service.addCustomer("ops-1", request(true)).getUserId()).isEqualTo(CUSTOMER_ID);

        ArgumentCaptor<Referral> referral = ArgumentCaptor.forClass(Referral.class);
        verify(referrals).save(referral.capture());
        assertThat(referral.getValue().getAgentUserId()).isEqualTo("ops-1");
    }

    @Test
    void aCallerWithNoRecordIsRefusedBeforeAnythingIsCreated() {
        when(users.findById("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addCustomer("ghost", request(false))).isInstanceOf(AgentNotFoundException.class);

        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());
    }

    @Test
    void aCollectedFeeNeedsAPaymentModeAndNothingIsCreatedWithout() {
        AgentAddCustomerRequest request = request(true);
        request.setPaymentMode(null);

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request)).isInstanceOf(PaymentModeRequiredException.class);

        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());
        verify(referrals, never()).save(any());
    }

    @Test
    void aForeignNumberIsSentToUamInE164() {
        when(uam.provisionCustomer("Asha Rao", "+14155552671", "asha@example.com", null, null))
                .thenReturn(new UamProvisioningClient.ProvisionedUser(CUSTOMER_ID, true));
        AgentAddCustomerRequest request = request(false);
        request.setMobile("+1 415 555 2671");

        assertThat(service.addCustomer(AGENT_ID, request).getUserId()).isEqualTo(CUSTOMER_ID);
        verify(uam).provisionCustomer("Asha Rao", "+14155552671", "asha@example.com", null, null);
    }

    @Test
    void anInvalidNumberIsRefusedBeforeAnythingIsCreated() {
        AgentAddCustomerRequest request = request(false);
        request.setMobile("12345");

        assertThatThrownBy(() -> service.addCustomer(AGENT_ID, request)).isInstanceOf(InvalidPhoneNumberException.class);
        verify(uam, never()).provisionCustomer(any(), any(), any(), any(), any());
    }

    private static AgentCollectFeeRequest collect(String planId, DomainEnums.OfflinePaymentMode mode, boolean consent) {
        AgentCollectFeeRequest request = new AgentCollectFeeRequest();
        request.setPlanId(planId);
        request.setPaymentMode(mode);
        request.setConsentCollected(consent);
        return request;
    }

    private void theAgentAddedTheCustomerWhoIsAwaitingPayment() {
        when(referrals.findByReferredUserId(CUSTOMER_ID)).thenReturn(List.of(Referral.builder().agentUserId(AGENT_ID).referredUserId(CUSTOMER_ID).build()));
        when(profiles.findByUserId(CUSTOMER_ID)).thenReturn(Optional.of(Profile.builder().id("profile-1").userId(CUSTOMER_ID).build()));
        when(offlinePayments.findCollected("profile-1")).thenReturn(Optional.empty());
    }

    @Test
    void anAgentCanCollectTheFeeLaterFromACustomerTheyAddedAndTheCustomerIsActivated() {
        theAgentAddedTheCustomerWhoIsAwaitingPayment();

        AgentCustomerResponse response = service.collectFee(AGENT_ID, CUSTOMER_ID, collect(null, DomainEnums.OfflinePaymentMode.CASH, true));

        assertThat(response.getFeeRecorded().value()).isEqualByComparingTo("1500");
        verify(offlinePayments).recordCollected(eq("profile-1"), eq(AGENT_ID), eq(new BigDecimal("1500")), eq("INR"),
                eq(DomainEnums.OfflinePaymentMode.CASH), any());
        verify(cashLedger).recordCollection(eq(AGENT_ID), eq("profile-1"), eq(Money.of(new BigDecimal("1500"), "INR")), any());
        verify(activation).activate(eq(AGENT_ID), eq(CUSTOMER_ID), any());
    }

    @Test
    void collectingLaterFollowsThePlanAndWaitsForOpsWhenApprovalIsRequired() {
        theAgentAddedTheCustomerWhoIsAwaitingPayment();
        onboarding.setApprovalRequired(true);
        when(plans.findById("plan-gold")).thenReturn(Optional.of(SubscriptionPlan.builder().id("plan-gold").name("Gold")
                .price(new BigDecimal("4999")).currency("INR").active(true).build()));

        service.collectFee(AGENT_ID, CUSTOMER_ID, collect("plan-gold", DomainEnums.OfflinePaymentMode.CASH, true));

        verify(offlinePayments).recordCollected(eq("profile-1"), eq(AGENT_ID), eq(new BigDecimal("4999")), eq("INR"), any(), any());
        verify(activation, never()).activate(any(), any(), any());
    }

    @Test
    void onlyTheAgentWhoAddedTheCustomerCanCollectTheirFee() {
        when(referrals.findByReferredUserId(CUSTOMER_ID)).thenReturn(List.of(Referral.builder().agentUserId("someone-else").referredUserId(CUSTOMER_ID).build()));

        assertThatThrownBy(() -> service.collectFee(AGENT_ID, CUSTOMER_ID, collect(null, DomainEnums.OfflinePaymentMode.CASH, true)))
                .isInstanceOf(CustomerNotFoundException.class);
        verify(offlinePayments, never()).recordCollected(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aCustomerWhoIsNotAwaitingPaymentCanNotHaveAFeeCollected() {
        theAgentAddedTheCustomerWhoIsAwaitingPayment();
        when(users.findById(CUSTOMER_ID)).thenReturn(Optional.of(User.builder().id(CUSTOMER_ID).email("asha@example.com")
                .roles(List.of(DomainEnums.Role.CUSTOMER)).accountStatus(DomainEnums.AccountStatus.ACTIVE).build()));

        assertThatThrownBy(() -> service.collectFee(AGENT_ID, CUSTOMER_ID, collect(null, DomainEnums.OfflinePaymentMode.CASH, true)))
                .isInstanceOf(InvalidCustomerActivationException.class);
    }

    @Test
    void collectingLaterNeedsAnAllowedModeAndTheAgentsConsent() {
        theAgentAddedTheCustomerWhoIsAwaitingPayment();

        assertThatThrownBy(() -> service.collectFee(AGENT_ID, CUSTOMER_ID, collect(null, DomainEnums.OfflinePaymentMode.UPI, true)))
                .isInstanceOf(PaymentModeNotAllowedException.class);
        assertThatThrownBy(() -> service.collectFee(AGENT_ID, CUSTOMER_ID, collect(null, DomainEnums.OfflinePaymentMode.CASH, false)))
                .isInstanceOf(ConsentRequiredException.class);
        verify(offlinePayments, never()).recordCollected(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aFeeAlreadyRecordedIsNotRecordedTwice() {
        theAgentAddedTheCustomerWhoIsAwaitingPayment();
        when(offlinePayments.findCollected("profile-1")).thenReturn(Optional.of(PaymentTransaction.builder().id("t1").build()));

        assertThatThrownBy(() -> service.collectFee(AGENT_ID, CUSTOMER_ID, collect(null, DomainEnums.OfflinePaymentMode.CASH, true)))
                .isInstanceOf(InvalidCustomerActivationException.class);
        verify(offlinePayments, never()).recordCollected(any(), any(), any(), any(), any(), any());
    }

    @Test
    void theOneTimePasswordOfANewAccountIsHeldUntilTheActivationMessage() {
        when(uam.provisionCustomer("Asha Rao", "+919876543210", "asha@example.com", null, null))
                .thenReturn(new UamProvisioningClient.ProvisionedUser(CUSTOMER_ID, true, "Temp#1234"));
        service.addCustomer(AGENT_ID, request(false));
        verify(issuedCredentials).remember(CUSTOMER_ID, "asha@example.com", "Temp#1234");
    }

    @Test
    void nothingIsHeldForAPersonWhoAlreadyHadAnAccount() {
        when(uam.provisionCustomer("Asha Rao", "+919876543210", "asha@example.com", null, null))
                .thenReturn(new UamProvisioningClient.ProvisionedUser(CUSTOMER_ID, false));

        service.addCustomer(AGENT_ID, request(false));
        verify(issuedCredentials, never()).remember(any(), any(), any());
    }

    @Test
    void aProfileAnAgentAddsIsApprovedAtOnceByDefault() {
        when(profileService.createProfile(eq(CUSTOMER_ID), any())).thenReturn(
                ProfileResponse.builder().id("profile-1").reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build());

        service.addCustomer(AGENT_ID, request(false));

        verify(profileReviews).approve(eq(AGENT_ID), eq("profile-1"), any());
    }

    @Test
    void whenTheDeploymentWantsModeratorReviewTheProfileKeepsWaiting() {
        onboarding.setProfileReviewRequired(true);
        when(profileService.createProfile(eq(CUSTOMER_ID), any())).thenReturn(
                ProfileResponse.builder().id("profile-1").reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build());

        service.addCustomer(AGENT_ID, request(false));

        verify(profileReviews, never()).approve(any(), any(), any());
    }

    private AgentAddCustomerRequest request(boolean feeCollected) {
        AgentAddCustomerRequest request = new AgentAddCustomerRequest();
        request.setEmail("Asha@Example.com");
        request.setMobile("9876543210");
        CreateProfileRequest profile = new CreateProfileRequest();
        profile.setFullName("Asha Rao");
        request.setProfile(profile);
        request.setFeeCollected(feeCollected);
        request.setConsentCollected(feeCollected);
        request.setPaymentMode(DomainEnums.OfflinePaymentMode.CASH);
        return request;
    }
}
