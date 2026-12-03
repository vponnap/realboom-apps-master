package com.matrimonial.api.service.ops;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.ActivateCustomerRequest;
import com.matrimonial.api.dto.CreditBalanceResponse;
import com.matrimonial.api.dto.CustomerActivationResponse;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.notification.AccountActivationNotifier;
import com.matrimonial.api.service.payment.OfflinePaymentService;
import com.matrimonial.api.service.referral.ReferralRewardService;
import com.matrimonial.api.exception.CreditPacksDiscontinuedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerActivationServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ProfileRepository profileRepository;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private ReferralRewardService referralRewardService;
    @Mock
    private OfflinePaymentService offlinePaymentService;
    @Mock
    private OperationalSettingsService operationalSettingsService;

    @Mock
    private AccountActivationNotifier activationNotifier;

    @Mock
    private com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    @org.junit.jupiter.api.BeforeEach
    void allowAllOrganizations() {
        org.mockito.Mockito.lenient().when(organizationVisibility.callerCanSee(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.lenient().when(organizationVisibility.callerCanSeeUser(org.mockito.ArgumentMatchers.any())).thenReturn(true);
    }

    @Mock
    private com.matrimonial.api.service.payment.SubscriptionService subscriptionService;

    @Mock
    private com.matrimonial.api.service.sales.MatrimonySalesJournalService salesJournal;

    @InjectMocks
    private CustomerActivationService service;

    private User customer(DomainEnums.AccountStatus status) {
        return User.builder().id("cust-1").email("c@example.com")
                .roles(List.of(DomainEnums.Role.CUSTOMER)).accountStatus(status).build();
    }

    private ActivateCustomerRequest request(DomainEnums.CreditType type, Integer amount) {
        ActivateCustomerRequest request = new ActivateCustomerRequest();
        request.setPaymentReference("UPI-123");
        request.setCreditType(type);
        request.setCreditAmount(amount);
        return request;
    }

    private User pending(String id, DomainEnums.RegistrationSource source, String tenant) {
        return User.builder().id(id).email(id + "@example.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.PENDING_ACTIVATION).registrationSource(source).tenantId(tenant)
                .createdAt(java.time.Instant.parse("2026-10-01T10:00:00Z")).build();
    }

    @Test
    void thePendingQueueCarriesTheSourceAndCanBeFilteredByIt() {
        when(userRepository.findByAccountStatus(DomainEnums.AccountStatus.PENDING_ACTIVATION)).thenReturn(List.of(
                pending("self-1", DomainEnums.RegistrationSource.SELF, "org-a"),
                pending("agent-1", DomainEnums.RegistrationSource.AGENT, "org-a"),
                pending("old-1", null, "org-a")));
        org.mockito.Mockito.lenient().when(profileRepository.findByUserId(any())).thenReturn(Optional.empty());

        var all = service.listPending(org.springframework.data.domain.PageRequest.of(0, 20));
        var selfOnly = service.listPending(org.springframework.data.domain.PageRequest.of(0, 20), DomainEnums.RegistrationSource.SELF);
        var agentOnly = service.listPending(org.springframework.data.domain.PageRequest.of(0, 20), DomainEnums.RegistrationSource.AGENT);

        assertThat(all.getContent()).extracting("userId").containsExactlyInAnyOrder("self-1", "agent-1", "old-1");
        assertThat(selfOnly.getContent()).extracting("userId").as("a record from before the source was tracked counts as self")
                .containsExactlyInAnyOrder("self-1", "old-1");
        assertThat(selfOnly.getContent()).extracting("registrationSource").containsOnly(DomainEnums.RegistrationSource.SELF);
        assertThat(agentOnly.getContent()).extracting("userId").containsExactly("agent-1");
    }

    @Test
    void anotherOrganizationsSelfRegisteredCustomersNeverAppearInTheQueue() {
        when(userRepository.findByAccountStatus(DomainEnums.AccountStatus.PENDING_ACTIVATION)).thenReturn(List.of(
                pending("mine", DomainEnums.RegistrationSource.SELF, "org-a"),
                pending("theirs", DomainEnums.RegistrationSource.SELF, "org-b")));
        when(organizationVisibility.callerCanSeeUser("theirs")).thenReturn(false);
        org.mockito.Mockito.lenient().when(profileRepository.findByUserId(any())).thenReturn(Optional.empty());

        var queue = service.listPending(org.springframework.data.domain.PageRequest.of(0, 20), DomainEnums.RegistrationSource.SELF);

        assertThat(queue.getContent()).extracting("userId").containsExactly("mine");
    }

    @Test
    void activatingACustomerEmailsThemTheirSignInDetails() {
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.PENDING_ACTIVATION)));
        when(profileRepository.findByUserId("cust-1")).thenReturn(Optional.of(Profile.builder().id("profile-1").fullName("Asha Rao").build()));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.activate("ops-1", "cust-1", request(null, null));

        verify(activationNotifier).notifyActivated("cust-1", "Asha Rao", "c@example.com", null);
    }

    @Test
    void aFailingEmailNeverUndoesTheActivation() {
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.PENDING_ACTIVATION)));
        when(profileRepository.findByUserId("cust-1")).thenReturn(Optional.of(Profile.builder().id("profile-1").build()));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.doThrow(new IllegalStateException("nms down")).when(activationNotifier).notifyActivated(any(), any(), any(), any());

        CustomerActivationResponse response = service.activate("ops-1", "cust-1", request(null, null));

        assertThat(response.getAccountStatus()).isEqualTo(DomainEnums.AccountStatus.ACTIVE);
    }

    @Test
    void anAlreadyActiveCustomerIsNotEmailedAgain() {
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.ACTIVE)));

        service.activate("ops-1", "cust-1", request(null, null));

        verify(activationNotifier, org.mockito.Mockito.never()).notifyActivated(any(), any(), any(), any());
    }

    @Test
    void activatesPendingCustomerAndAuditsWithoutGrantingCredits() {
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.PENDING_ACTIVATION)));
        when(profileRepository.findByUserId("cust-1")).thenReturn(Optional.of(Profile.builder().id("profile-1").build()));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerActivationResponse response = service.activate("ops-1", "cust-1", request(null, null));

        assertThat(response.getAccountStatus()).isEqualTo(DomainEnums.AccountStatus.ACTIVE);
        assertThat(response.getCreditBalance()).isNull();
        verify(auditLogService).record(any(), any(), any(), any(), any());
        verify(referralRewardService).rewardFor("ops-1", "cust-1");
        verify(offlinePaymentService).settle(eq("profile-1"), any(), any(), any(), any());
    }

    /** Credits come only from the RealBoom wallet: an activation asking for credits is refused before anything changes. */
    @Test
    void activationWithCreditsIsGoneAndChangesNothing() {
        assertThatThrownBy(() -> service.activate("ops-1", "cust-1", request(DomainEnums.CreditType.CONTACT_REVEAL, 10)))
                .isInstanceOf(CreditPacksDiscontinuedException.class);
        assertThatThrownBy(() -> service.activate("ops-1", "cust-1", request(DomainEnums.CreditType.CONTACT_REVEAL, null)))
                .isInstanceOf(CreditPacksDiscontinuedException.class);

        verify(userRepository, never()).save(any());
        verifyNoInteractions(referralRewardService, offlinePaymentService);
    }

    @Test
    void manualCreditGrantIsGone() {
        assertThatThrownBy(() -> service.grantCredits("ops-1", "cust-1", new com.matrimonial.api.dto.GrantCreditsRequest()))
                .isInstanceOf(CreditPacksDiscontinuedException.class);
        verifyNoInteractions(userRepository, auditLogService);
    }

    @Test
    void suspendedAccountIsNotSilentlyReactivated() {
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.SUSPENDED)));

        assertThatThrownBy(() -> service.activate("ops-1", "cust-1", request(null, null)))
                .isInstanceOf(InvalidCustomerActivationException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void opsAccountIsNotACustomer() {
        User ops = User.builder().id("ops-2").roles(List.of(DomainEnums.Role.OPS))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).build();
        when(userRepository.findById("ops-2")).thenReturn(Optional.of(ops));

        assertThatThrownBy(() -> service.activate("ops-1", "ops-2", request(null, null)))
                .isInstanceOf(CustomerNotFoundException.class);
    }

    @Test
    void aChosenPlanSettlesAtItsPriceAndStartsItsSubscription() {
        var plan = com.matrimonial.api.domain.SubscriptionPlan.builder().id("gold").name("Gold").durationDays(180)
                .price(new java.math.BigDecimal("4999")).currency("INR").active(true).build();
        var payment = com.matrimonial.api.domain.PaymentTransaction.builder().id("pay-1").profileId("profile-1")
                .amount(plan.getPrice()).currency("INR").build();
        var subscription = com.matrimonial.api.domain.Subscription.builder().expiresAt(java.time.Instant.parse("2027-04-15T00:00:00Z")).build();
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.PENDING_ACTIVATION)));
        when(profileRepository.findByUserId("cust-1")).thenReturn(Optional.of(Profile.builder().id("profile-1").build()));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(subscriptionService.activePlanOrThrow("gold")).thenReturn(plan);
        when(offlinePaymentService.settle(eq("profile-1"), eq(plan.getPrice()), any(), eq("INR"), eq("UPI-123"))).thenReturn(Optional.of(payment));
        when(subscriptionService.grantForOfflinePayment("profile-1", plan, "pay-1")).thenReturn(subscription);

        ActivateCustomerRequest request = request(null, null);
        request.setPlanId("gold");
        request.setAmountReceived(Money.of(new java.math.BigDecimal("1"), "INR"));
        CustomerActivationResponse response = service.activate("ops-1", "cust-1", request);

        assertThat(response.getPlanName()).isEqualTo("Gold");
        assertThat(response.getPlanExpiresAt()).isEqualTo(subscription.getExpiresAt());
    }

    @Test
    void anUnknownPlanIsRefusedBeforeTheAccountChanges() {
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.PENDING_ACTIVATION)));
        when(subscriptionService.activePlanOrThrow("nope")).thenThrow(new com.matrimonial.api.exception.SubscriptionPlanNotFoundException());

        ActivateCustomerRequest request = request(null, null);
        request.setPlanId("nope");

        assertThatThrownBy(() -> service.activate("ops-1", "cust-1", request))
                .isInstanceOf(com.matrimonial.api.exception.SubscriptionPlanNotFoundException.class);
        verify(userRepository, never()).save(any(User.class));
    }

    // --- decision 4: a fee only Ops confirmed is booked as an OFFLINE sale ------------------------------------------------------

    @Test
    void aFeePaidStraightToTheTeamIsBookedAsASaleWithTheConfirmingOpsUserAsCollector() {
        var settled = com.matrimonial.api.domain.PaymentTransaction.builder().id("pay-2").profileId("profile-1")
                .type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE).gatewayType(DomainEnums.PaymentGatewayType.OFFLINE)
                .status(DomainEnums.PaymentStatus.SUCCEEDED).amount(new java.math.BigDecimal("1500")).currency("INR")
                .gatewayReference("paid to the team; confirmed by ops: NEFT-9").build();
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.PENDING_ACTIVATION)));
        when(profileRepository.findByUserId("cust-1")).thenReturn(Optional.of(Profile.builder().id("profile-1").build()));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(offlinePaymentService.settle(eq("profile-1"), any(), any(), any(), any())).thenReturn(Optional.of(settled));

        service.activate("ops-1", "cust-1", request(null, null));

        verify(salesJournal).recordOpsConfirmedSale("ops-1", settled);
    }

    @Test
    void nothingSettledMeansNoSaleAndARepeatedActivationBooksNothing() {
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer(DomainEnums.AccountStatus.ACTIVE)));

        service.activate("ops-1", "cust-1", request(null, null));

        verifyNoInteractions(salesJournal);
    }
}
