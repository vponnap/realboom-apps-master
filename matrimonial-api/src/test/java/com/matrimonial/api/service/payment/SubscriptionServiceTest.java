package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.PurchaseCheckoutResponse;
import com.matrimonial.api.dto.SubscriptionResponse;
import com.matrimonial.api.exception.PaymentNotSucceededException;
import com.matrimonial.api.exception.PaymentTransactionAccessDeniedException;
import com.matrimonial.api.exception.SubscriptionNotFoundException;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.sales.MatrimonySalesJournalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionServiceTest {

    @Mock
    private ProfileService profileService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SubscriptionPlanService subscriptionPlanService;

    @Mock
    private SubscriptionRepository subscriptionRepository;

    @Mock
    private PaymentTransactionService paymentTransactionService;

    @Mock
    private MatrimonySalesJournalService salesJournal;

    private SubscriptionService subscriptionService;

    private final Profile profile = Profile.builder().id("profile-1").userId("user-1").fullName("Alice").build();
    private final SubscriptionPlan plan = SubscriptionPlan.builder().id("plan-1").name("Premium Monthly")
            .durationDays(30).price(new BigDecimal("299.00")).currency("INR").active(true).build();

    @BeforeEach
    void setUp() {
        subscriptionService = new SubscriptionService(profileService, userRepository, subscriptionPlanService,
                subscriptionRepository, paymentTransactionService, salesJournal);
    }

    @Test
    void purchaseInitiatesAPaymentAndReturnsCheckoutInfo() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(subscriptionPlanService.findActiveOrThrow("plan-1")).thenReturn(plan);
        when(userRepository.findById("user-1")).thenReturn(Optional.of(User.builder().id("user-1").email("alice@test.local").build()));
        PaymentTransaction transaction = paymentTransaction();
        when(paymentTransactionService.initiate(eq("profile-1"), eq(DomainEnums.PaymentTransactionType.SUBSCRIPTION), eq("plan-1"),
                eq(plan.getPrice()), eq(plan.getCurrency()), eq(plan.getName()), any())).thenReturn(
                new PaymentInitiationResult(transaction, "https://checkout.example/pay", null, null,
                        DomainEnums.CheckoutCompletionMode.REDIRECT));

        PurchaseCheckoutResponse response = subscriptionService.purchase("user-1", "plan-1");

        assertThat(response.getTransactionId()).isEqualTo("txn-1");
        assertThat(response.getRedirectUrl()).isEqualTo("https://checkout.example/pay");
    }

    @Test
    void confirmPurchaseActivatesASubscriptionWhenPaymentSucceeded() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        PaymentTransaction succeeded = paymentTransaction();
        succeeded.setStatus(DomainEnums.PaymentStatus.SUCCEEDED);
        when(paymentTransactionService.refreshStatus("txn-1")).thenReturn(succeeded);
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of());
        when(subscriptionPlanService.findByIdOrThrow("plan-1")).thenReturn(plan);
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));

        SubscriptionResponse response = subscriptionService.confirmPurchase("user-1", "txn-1");

        assertThat(response.getStatus()).isEqualTo(DomainEnums.SubscriptionStatus.ACTIVE);
        assertThat(response.getPlanName()).isEqualTo("Premium Monthly");
        // the paid purchase is handed to the sales journal once, with its payment (the journal itself checks the switch)
        verify(salesJournal).recordGatewaySale(succeeded);
    }

    @Test
    void confirmPurchaseThrowsWhenPaymentNotYetSucceeded() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        PaymentTransaction pending = paymentTransaction();
        when(paymentTransactionService.refreshStatus("txn-1")).thenReturn(pending);
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of());

        assertThatThrownBy(() -> subscriptionService.confirmPurchase("user-1", "txn-1"))
                .isInstanceOf(PaymentNotSucceededException.class);
        verify(subscriptionRepository, never()).save(any());
        verify(salesJournal, never()).recordGatewaySale(any());
    }

    @Test
    void confirmPurchaseRejectsATransactionBelongingToAnotherProfile() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        PaymentTransaction othersTransaction = paymentTransaction();
        othersTransaction.setProfileId("someone-elses-profile");
        when(paymentTransactionService.refreshStatus("txn-1")).thenReturn(othersTransaction);

        assertThatThrownBy(() -> subscriptionService.confirmPurchase("user-1", "txn-1"))
                .isInstanceOf(PaymentTransactionAccessDeniedException.class);
    }

    @Test
    void confirmPurchaseIsIdempotentWhenAlreadyFulfilled() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        PaymentTransaction succeeded = paymentTransaction();
        succeeded.setStatus(DomainEnums.PaymentStatus.SUCCEEDED);
        when(paymentTransactionService.refreshStatus("txn-1")).thenReturn(succeeded);
        Subscription existing = existingSubscription();
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of(existing));
        when(subscriptionPlanService.findByIdOrThrow("plan-1")).thenReturn(plan);

        SubscriptionResponse response = subscriptionService.confirmPurchase("user-1", "txn-1");

        assertThat(response.getId()).isEqualTo(existing.getId());
        verify(subscriptionRepository, never()).save(any());
        // a repeat confirmation records no second sale
        verify(salesJournal, never()).recordGatewaySale(any());
    }

    @Test
    void getMyCurrentSubscriptionReturnsEmptyWhenNoneActive() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of());

        assertThat(subscriptionService.getMyCurrentSubscription("user-1")).isEmpty();
    }

    @Test
    void getMyCurrentSubscriptionIgnoresAnExpiredSubscription() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        Subscription expired = existingSubscription();
        expired.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of(expired));

        assertThat(subscriptionService.getMyCurrentSubscription("user-1")).isEmpty();
    }

    @Test
    void cancelMarksTheActiveSubscriptionCancelled() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        Subscription active = existingSubscription();
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of(active));
        when(subscriptionPlanService.findByIdOrThrow("plan-1")).thenReturn(plan);
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));

        SubscriptionResponse response = subscriptionService.cancel("user-1");

        assertThat(response.getStatus()).isEqualTo(DomainEnums.SubscriptionStatus.CANCELLED);
    }

    @Test
    void cancelThrowsWhenNoActiveSubscriptionExists() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of());

        assertThatThrownBy(() -> subscriptionService.cancel("user-1"))
                .isInstanceOf(SubscriptionNotFoundException.class);
    }

    @Test
    void isActiveReflectsAGenuinelyActiveSubscription() {
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of(existingSubscription()));

        assertThat(subscriptionService.isActive("profile-1")).isTrue();
    }

    @Test
    void isActiveIsFalseWithNoSubscriptions() {
        when(subscriptionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of());

        assertThat(subscriptionService.isActive("profile-1")).isFalse();
    }

    private PaymentTransaction paymentTransaction() {
        Instant now = Instant.now();
        return PaymentTransaction.builder()
                .id("txn-1")
                .profileId("profile-1")
                .type(DomainEnums.PaymentTransactionType.SUBSCRIPTION)
                .referenceId("plan-1")
                .amount(plan.getPrice())
                .currency(plan.getCurrency())
                .status(DomainEnums.PaymentStatus.PENDING)
                .gatewayType(DomainEnums.PaymentGatewayType.DEV_LOGGING)
                .gatewayReference("dev-ref-1")
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private Subscription existingSubscription() {
        Instant now = Instant.now();
        return Subscription.builder()
                .id("sub-1")
                .profileId("profile-1")
                .planId("plan-1")
                .paymentTransactionId("txn-1")
                .startedAt(now)
                .expiresAt(now.plus(30, ChronoUnit.DAYS))
                .status(DomainEnums.SubscriptionStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
