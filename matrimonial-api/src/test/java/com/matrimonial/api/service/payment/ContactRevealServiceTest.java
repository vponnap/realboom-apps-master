package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.ContactReveal;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.exception.InsufficientCreditsException;
import com.matrimonial.api.exception.WalletUnavailableException;
import com.matrimonial.api.repository.ContactRevealRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.wallet.CreditAction;
import com.matrimonial.api.service.wallet.WalletCreditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactRevealServiceTest {

    @Mock
    private ContactRevealRepository contactRevealRepository;

    @Mock
    private SubscriptionService subscriptionService;

    @Mock
    private WalletCreditService walletCreditService;

    @Mock
    private ProfileRepository profileRepository;

    private ContactRevealService contactRevealService;

    @BeforeEach
    void setUp() {
        contactRevealService = new ContactRevealService(contactRevealRepository, subscriptionService,
                walletCreditService, profileRepository);
    }

    private void viewerIsUser1() {
        when(profileRepository.findById("profile-1"))
                .thenReturn(Optional.of(Profile.builder().id("profile-1").userId("user-1").build()));
    }

    @SuppressWarnings("unchecked")
    private void walletRunsTheBenefit() {
        when(walletCreditService.spend(eq("user-1"), eq(CreditAction.CONTACT_REVEAL), eq("profile-9"), eq("profile-9"),
                any())).thenAnswer(inv -> ((Supplier<Object>) inv.getArgument(4)).get());
    }

    @Test
    void grantsAccessToOwnProfileWithoutTouchingSubscriptionOrCredits() {
        assertThat(contactRevealService.hasAccess("profile-1", "profile-1")).isTrue();
        verifyNoSubscriptionOrCreditCheck();
    }

    @Test
    void grantsAccessWhenAlreadyRevealedWithoutRechargingCredits() {
        when(contactRevealRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-9"))
                .thenReturn(Optional.of(ContactReveal.builder().id("reveal-1").build()));

        assertThat(contactRevealService.hasAccess("profile-1", "profile-9")).isTrue();

        verifyNoSubscriptionOrCreditCheck();
    }

    @Test
    void grantsFreeAccessForActiveSubscriberWithoutCreatingARevealRow() {
        when(contactRevealRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-9"))
                .thenReturn(Optional.empty());
        when(subscriptionService.activeMembership("profile-1")).thenReturn(java.util.Optional.of(new SubscriptionService.ActiveMembership(
                com.matrimonial.api.domain.Subscription.builder().startedAt(java.time.Instant.now()).build(),
                com.matrimonial.api.domain.SubscriptionPlan.builder().contactViews(-1).build())));

        assertThat(contactRevealService.hasAccess("profile-1", "profile-9")).isTrue();

        verify(walletCreditService, never()).spend(anyString(), any(), anyString(), anyString(), any());
        verify(contactRevealRepository, never()).save(any());
    }

    @Test
    void chargesTheWalletOfTheViewersUserAndRecordsARevealRowWhenNotSubscribed() {
        when(contactRevealRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-9"))
                .thenReturn(Optional.empty());
        when(subscriptionService.activeMembership("profile-1")).thenReturn(java.util.Optional.empty());
        viewerIsUser1();
        walletRunsTheBenefit();

        assertThat(contactRevealService.hasAccess("profile-1", "profile-9")).isTrue();

        verify(walletCreditService).spend(eq("user-1"), eq(CreditAction.CONTACT_REVEAL), eq("profile-9"),
                eq("profile-9"), any());
        ArgumentCaptor<ContactReveal> captor = ArgumentCaptor.forClass(ContactReveal.class);
        verify(contactRevealRepository).save(captor.capture());
        assertThat(captor.getValue().getViewerProfileId()).isEqualTo("profile-1");
        assertThat(captor.getValue().getViewedProfileId()).isEqualTo("profile-9");
    }

    @Test
    void deniesAccessWhenNotSubscribedAndOutOfCredits() {
        when(contactRevealRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-9"))
                .thenReturn(Optional.empty());
        when(subscriptionService.activeMembership("profile-1")).thenReturn(java.util.Optional.empty());
        viewerIsUser1();
        when(walletCreditService.spend(eq("user-1"), eq(CreditAction.CONTACT_REVEAL), eq("profile-9"), eq("profile-9"),
                any())).thenThrow(new InsufficientCreditsException());

        assertThat(contactRevealService.hasAccess("profile-1", "profile-9")).isFalse();

        verify(contactRevealRepository, never()).save(any());
    }

    /** An outage is never treated as "access granted" or as "no credits": it surfaces as 503. */
    @Test
    void walletOutageSurfacesAndRevealsNothing() {
        when(contactRevealRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-9"))
                .thenReturn(Optional.empty());
        when(subscriptionService.activeMembership("profile-1")).thenReturn(java.util.Optional.empty());
        viewerIsUser1();
        when(walletCreditService.spend(eq("user-1"), eq(CreditAction.CONTACT_REVEAL), eq("profile-9"), eq("profile-9"),
                any())).thenThrow(new WalletUnavailableException("down", null));

        assertThatThrownBy(() -> contactRevealService.hasAccess("profile-1", "profile-9"))
                .isInstanceOf(WalletUnavailableException.class);
        verify(contactRevealRepository, never()).save(any());
    }

    private void verifyNoSubscriptionOrCreditCheck() {
        verify(subscriptionService, never()).activeMembership(any());
        verify(walletCreditService, never()).spend(anyString(), any(), anyString(), anyString(), any());
    }

    private void cappedPlan(int included, long alreadyUsed) {
        when(contactRevealRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-9")).thenReturn(Optional.empty());
        when(subscriptionService.activeMembership("profile-1")).thenReturn(java.util.Optional.of(new SubscriptionService.ActiveMembership(
                com.matrimonial.api.domain.Subscription.builder().startedAt(java.time.Instant.parse("2026-10-01T00:00:00Z")).build(),
                com.matrimonial.api.domain.SubscriptionPlan.builder().contactViews(included).build())));
        org.mockito.Mockito.lenient().when(contactRevealRepository.countByViewerProfileIdAndRevealedAtAfter(eq("profile-1"), any())).thenReturn(alreadyUsed);
    }

    @Test
    void aCappedPlanRevealsForFreeWhileThereAreViewsLeftAndRecordsTheReveal() {
        cappedPlan(5, 4);

        assertThat(contactRevealService.hasAccess("profile-1", "profile-9")).isTrue();

        verify(walletCreditService, never()).spend(anyString(), any(), anyString(), anyString(), any());
        verify(contactRevealRepository).save(any());
    }

    @Test
    void pastTheCapTheNextRevealIsPaidFromTheWallet() {
        cappedPlan(5, 5);
        viewerIsUser1();
        walletRunsTheBenefit();

        assertThat(contactRevealService.hasAccess("profile-1", "profile-9")).isTrue();

        verify(walletCreditService).spend(eq("user-1"), eq(CreditAction.CONTACT_REVEAL), eq("profile-9"), eq("profile-9"), any());
    }

    @Test
    void aPlanWithNoIncludedViewsPaysFromTheWalletFromTheFirstReveal() {
        cappedPlan(0, 0);
        viewerIsUser1();
        walletRunsTheBenefit();

        assertThat(contactRevealService.hasAccess("profile-1", "profile-9")).isTrue();

        verify(walletCreditService).spend(eq("user-1"), eq(CreditAction.CONTACT_REVEAL), eq("profile-9"), eq("profile-9"), any());
    }
}
