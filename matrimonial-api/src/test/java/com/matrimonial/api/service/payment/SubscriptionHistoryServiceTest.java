package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.dto.SubscriptionHistoryResponse;
import com.matrimonial.api.repository.ContactRevealRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import com.matrimonial.api.service.profile.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SubscriptionHistoryServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-18T00:00:00Z");

    private final ProfileService profileService = mock(ProfileService.class);
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
    private final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    private final PaymentTransactionRepository payments = mock(PaymentTransactionRepository.class);
    private final ContactRevealRepository reveals = mock(ContactRevealRepository.class);
    private final InterestRepository interests = mock(InterestRepository.class);
    private final OrganizationVisibility organizations = mock(OrganizationVisibility.class);
    private final com.matrimonial.api.repository.MessageRepository messages = mock(com.matrimonial.api.repository.MessageRepository.class);
    private final com.matrimonial.api.repository.ProfileViewRepository views = mock(com.matrimonial.api.repository.ProfileViewRepository.class);
    private final com.matrimonial.api.repository.FavoriteRepository favorites = mock(com.matrimonial.api.repository.FavoriteRepository.class);
    private final com.matrimonial.api.repository.SearchActivityRepository searches = mock(com.matrimonial.api.repository.SearchActivityRepository.class);
    private SubscriptionHistoryService service;

    @BeforeEach
    void setUp() {
        service = new SubscriptionHistoryService(profileService, profiles, users, subscriptions, plans, payments, reveals, interests,
                organizations, Clock.fixed(NOW, ZoneOffset.UTC), messages, views, favorites, searches);
        when(plans.findById("gold")).thenReturn(Optional.of(SubscriptionPlan.builder().id("gold").name("Gold")
                .tier(DomainEnums.PlanTier.GOLD).currency("INR").contactViews(30).build()));
        when(payments.findById("pay-1")).thenReturn(Optional.of(PaymentTransaction.builder().id("pay-1")
                .amount(new BigDecimal("1999")).currency("INR").build()));
    }

    private Subscription subscription(String id, Instant start, Instant end, DomainEnums.SubscriptionStatus status) {
        return Subscription.builder().id(id).profileId("p1").planId("gold").paymentTransactionId("pay-1")
                .startedAt(start).expiresAt(end).status(status).createdAt(start).updatedAt(start).build();
    }

    @Test
    void aRunningPlanIsCurrentAndCountsUsageUpToNow() {
        Instant start = Instant.parse("2026-10-01T00:00:00Z");
        when(profileService.findOwnProfileOrThrow("u1")).thenReturn(Profile.builder().id("p1").build());
        when(subscriptions.findByProfileIdOrderByCreatedAtDesc("p1"))
                .thenReturn(List.of(subscription("s1", start, Instant.parse("2027-04-01T00:00:00Z"), DomainEnums.SubscriptionStatus.ACTIVE)));
        when(reveals.countByViewerProfileIdAndRevealedAtAfter(eq("p1"), eq(start.minusMillis(1)))).thenReturn(12L);
        when(reveals.countByViewerProfileIdAndRevealedAtAfter(eq("p1"), eq(NOW))).thenReturn(0L);
        when(interests.countBySenderProfileIdAndCreatedAtAfter(eq("p1"), eq(start.minusMillis(1)))).thenReturn(40L);
        when(interests.countBySenderProfileIdAndCreatedAtAfter(eq("p1"), eq(NOW))).thenReturn(0L);

        SubscriptionHistoryResponse row = service.mine("u1").get(0);

        assertThat(row.isCurrent()).isTrue();
        assertThat(row.getStatus()).isEqualTo(DomainEnums.SubscriptionStatus.ACTIVE);
        assertThat(row.getPlanName()).isEqualTo("Gold");
        assertThat(row.getTier()).isEqualTo("GOLD");
        assertThat(row.getAmount().value()).isEqualByComparingTo("1999");
        assertThat(row.getContactViewsUsed()).isEqualTo(12);
        assertThat(row.getContactViewsIncluded()).isEqualTo(30);
        assertThat(row.getInterestsSent()).isEqualTo(40);
    }

    @Test
    void aPlanPastItsEndIsReportedExpiredAndUsageStopsAtItsEnd() {
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        Instant end = Instant.parse("2026-04-01T00:00:00Z");
        when(profileService.findOwnProfileOrThrow("u1")).thenReturn(Profile.builder().id("p1").build());
        when(subscriptions.findByProfileIdOrderByCreatedAtDesc("p1"))
                .thenReturn(List.of(subscription("s1", start, end, DomainEnums.SubscriptionStatus.ACTIVE)));
        when(reveals.countByViewerProfileIdAndRevealedAtAfter(eq("p1"), eq(start.minusMillis(1)))).thenReturn(50L);
        when(reveals.countByViewerProfileIdAndRevealedAtAfter(eq("p1"), eq(end))).thenReturn(20L);
        when(interests.countBySenderProfileIdAndCreatedAtAfter(any(), any())).thenReturn(0L);

        SubscriptionHistoryResponse row = service.mine("u1").get(0);

        assertThat(row.isCurrent()).isFalse();
        assertThat(row.getStatus()).isEqualTo(DomainEnums.SubscriptionStatus.EXPIRED);
        assertThat(row.getContactViewsUsed()).isEqualTo(30);
    }

    @Test
    void messagesViewsFavouritesAndPremiumSearchesAreCountedInsideTheRunningPlansDatesOnly() {
        Instant start = Instant.parse("2026-10-01T00:00:00Z");
        when(profileService.findOwnProfileOrThrow("u1")).thenReturn(Profile.builder().id("p1").build());
        when(subscriptions.findByProfileIdOrderByCreatedAtDesc("p1"))
                .thenReturn(List.of(subscription("s1", start, Instant.parse("2027-04-01T00:00:00Z"), DomainEnums.SubscriptionStatus.ACTIVE)));
        // the window of a running plan is [its start, now): the end of the plan is in the future and is not used
        when(messages.countSentByProfileBetween("p1", start, NOW)).thenReturn(7L);
        when(views.countViewsOfProfileBetween("p1", start, NOW)).thenReturn(5L);
        when(favorites.countSavedByProfileBetween("p1", start, NOW)).thenReturn(3L);
        when(searches.countByProfileBetween("p1", start, NOW)).thenReturn(2L);

        SubscriptionHistoryResponse row = service.mine("u1").get(0);

        assertThat(row.getMessagesSent()).isEqualTo(7);
        assertThat(row.getProfileViewsReceived()).isEqualTo(5);
        assertThat(row.getProfilesSaved()).isEqualTo(3);
        assertThat(row.getPremiumSearches()).isEqualTo(2);
    }

    @Test
    void anExpiredPlansExtraUsageStopsAtItsEndAndAnythingAfterIsNotCounted() {
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        Instant end = Instant.parse("2026-04-01T00:00:00Z");
        when(profileService.findOwnProfileOrThrow("u1")).thenReturn(Profile.builder().id("p1").build());
        when(subscriptions.findByProfileIdOrderByCreatedAtDesc("p1"))
                .thenReturn(List.of(subscription("s1", start, end, DomainEnums.SubscriptionStatus.ACTIVE)));
        when(messages.countSentByProfileBetween("p1", start, end)).thenReturn(11L);
        // a window that runs to "now" would count more, and must not be asked for
        when(messages.countSentByProfileBetween("p1", start, NOW)).thenReturn(99L);

        SubscriptionHistoryResponse row = service.mine("u1").get(0);

        assertThat(row.getStatus()).isEqualTo(DomainEnums.SubscriptionStatus.EXPIRED);
        assertThat(row.getMessagesSent()).isEqualTo(11);
    }

    @Test
    void aCancelledPlansUsageStopsWhereItWasCancelled() {
        Instant start = Instant.parse("2026-10-01T00:00:00Z");
        Instant cancelled = Instant.parse("2026-10-10T00:00:00Z");
        when(profileService.findOwnProfileOrThrow("u1")).thenReturn(Profile.builder().id("p1").build());
        when(subscriptions.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(
                Subscription.builder().id("s1").profileId("p1").planId("gold").startedAt(start).expiresAt(Instant.parse("2027-04-01T00:00:00Z"))
                        .status(DomainEnums.SubscriptionStatus.CANCELLED).createdAt(start).updatedAt(cancelled).build()));
        when(searches.countByProfileBetween("p1", start, cancelled)).thenReturn(4L);

        assertThat(service.mine("u1").get(0).getPremiumSearches()).isEqualTo(4);
    }

    @Test
    void opsSeesOnlyTheMembersOfTheirOwnOrganizationWithWhoTheyAre() {
        Instant start = Instant.parse("2026-10-01T00:00:00Z");
        Instant end = Instant.parse("2027-04-01T00:00:00Z");
        when(subscriptions.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE)).thenReturn(List.of(
                Subscription.builder().id("mine").profileId("p1").planId("gold").startedAt(start).expiresAt(end)
                        .status(DomainEnums.SubscriptionStatus.ACTIVE).createdAt(start).updatedAt(start).build(),
                Subscription.builder().id("theirs").profileId("p2").planId("gold").startedAt(start).expiresAt(end)
                        .status(DomainEnums.SubscriptionStatus.ACTIVE).createdAt(start).updatedAt(start).build()));
        when(subscriptions.findByStatus(DomainEnums.SubscriptionStatus.EXPIRED)).thenReturn(List.of());
        when(subscriptions.findByStatus(DomainEnums.SubscriptionStatus.CANCELLED)).thenReturn(List.of());
        when(organizations.callerCanSeeProfileId("p1")).thenReturn(true);
        when(organizations.callerCanSeeProfileId("p2")).thenReturn(false);
        when(profiles.findById("p1")).thenReturn(Optional.of(Profile.builder().id("p1").userId("u1").fullName("Asha Rao").build()));
        when(users.findById("u1")).thenReturn(Optional.of(com.matrimonial.api.domain.User.builder().id("u1").email("asha@example.com").build()));
        when(reveals.countByViewerProfileIdAndRevealedAtAfter(any(), any())).thenReturn(0L);
        when(interests.countBySenderProfileIdAndCreatedAtAfter(any(), any())).thenReturn(0L);

        var page = service.members(PageRequest.of(0, 20));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getMemberName()).isEqualTo("Asha Rao");
        assertThat(page.getContent().get(0).getMemberEmail()).isEqualTo("asha@example.com");
    }
}
