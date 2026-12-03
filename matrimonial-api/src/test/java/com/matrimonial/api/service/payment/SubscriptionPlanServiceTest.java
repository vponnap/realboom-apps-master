package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.dto.CreateSubscriptionPlanRequest;
import com.matrimonial.api.dto.SubscriptionPlanResponse;
import com.matrimonial.api.exception.DuplicateSubscriptionPlanException;
import com.matrimonial.api.exception.SubscriptionPlanNotFoundException;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionPlanServiceTest {

    @Mock
    private SubscriptionPlanRepository subscriptionPlanRepository;

    @Mock
    private com.matrimonial.api.repository.SubscriptionRepository subscriptionRepository;

    @Mock
    private com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    @Mock
    private PlanOwnership planOwnership;

    @org.junit.jupiter.api.BeforeEach
    void everyPlanIsVisibleAndChangeable() {
        org.mockito.Mockito.lenient().when(planOwnership.canSee(any())).thenReturn(true);
        org.mockito.Mockito.lenient().when(planOwnership.canChange(any())).thenReturn(true);
    }

    @Spy
    private java.time.Clock clock = java.time.Clock.fixed(Instant.parse("2026-10-17T00:00:00Z"), java.time.ZoneOffset.UTC);

    @InjectMocks
    private SubscriptionPlanService subscriptionPlanService;

    private CreateSubscriptionPlanRequest request(String name) {
        CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest();
        request.setName(name);
        request.setDurationDays(30);
        request.setPrice(Money.of(new BigDecimal("299.00"), "INR"));
        return request;
    }

    @Test
    void createSavesANewActivePlan() {
        when(subscriptionPlanRepository.findByActiveTrue()).thenReturn(List.of());
        when(subscriptionPlanRepository.save(any(SubscriptionPlan.class))).thenAnswer(inv -> inv.getArgument(0));

        SubscriptionPlanResponse response = subscriptionPlanService.create(request("Premium Monthly"));

        assertThat(response.getName()).isEqualTo("Premium Monthly");
        assertThat(response.isActive()).isTrue();
    }

    @Test
    void createRejectsADuplicateActivePlanNameCaseInsensitively() {
        when(subscriptionPlanRepository.findByActiveTrue()).thenReturn(List.of(
                SubscriptionPlan.builder().name("premium monthly").active(true).build()));

        assertThatThrownBy(() -> subscriptionPlanService.create(request("Premium Monthly")))
                .isInstanceOf(DuplicateSubscriptionPlanException.class);
    }

    @Test
    void deactivateFlipsThePlanInactive() {
        SubscriptionPlan plan = SubscriptionPlan.builder().id("plan-1").active(true).createdAt(Instant.now()).build();
        when(subscriptionPlanRepository.findById("plan-1")).thenReturn(Optional.of(plan));
        when(subscriptionPlanRepository.save(any(SubscriptionPlan.class))).thenAnswer(inv -> inv.getArgument(0));

        SubscriptionPlanResponse response = subscriptionPlanService.deactivate("plan-1");

        assertThat(response.isActive()).isFalse();
    }

    @Test
    void deactivateThrowsWhenPlanMissing() {
        when(subscriptionPlanRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> subscriptionPlanService.deactivate("missing"))
                .isInstanceOf(SubscriptionPlanNotFoundException.class);
    }

    @Test
    void findActiveOrThrowRejectsADeactivatedPlan() {
        SubscriptionPlan inactivePlan = SubscriptionPlan.builder().id("plan-1").active(false).build();
        when(subscriptionPlanRepository.findById("plan-1")).thenReturn(Optional.of(inactivePlan));

        assertThatThrownBy(() -> subscriptionPlanService.findActiveOrThrow("plan-1"))
                .isInstanceOf(SubscriptionPlanNotFoundException.class);
    }

    @Test
    void listActiveReturnsOnlyActivePlans() {
        when(subscriptionPlanRepository.findByActiveTrue()).thenReturn(List.of(
                SubscriptionPlan.builder().id("plan-1").name("Premium Monthly").active(true).build()));

        List<SubscriptionPlanResponse> plans = subscriptionPlanService.listActive(PageRequest.of(0, 20)).getContent();

        assertThat(plans).hasSize(1);
        assertThat(plans.get(0).getId()).isEqualTo("plan-1");
    }

    @Test
    void aPlanLeftWithoutEntitlementsGrantsWhatEverySubscriptionAlwaysDid() {
        when(subscriptionPlanRepository.findByActiveTrue()).thenReturn(List.of());
        when(subscriptionPlanRepository.save(any(SubscriptionPlan.class))).thenAnswer(inv -> inv.getArgument(0));

        SubscriptionPlanResponse response = subscriptionPlanService.create(request("Legacy"));

        assertThat(response.getContactViews()).isEqualTo(-1);
        assertThat(response.isUnlimitedInterests()).isTrue();
        assertThat(response.isPremiumSearchFilters()).isTrue();
        assertThat(response.isProfileHighlight()).isFalse();
    }

    @Test
    void createStoresTheTierBenefitsAndTheDiscount() {
        when(subscriptionPlanRepository.findByActiveTrue()).thenReturn(List.of());
        when(subscriptionPlanRepository.save(any(SubscriptionPlan.class))).thenAnswer(inv -> inv.getArgument(0));
        CreateSubscriptionPlanRequest request = request("Gold 6 months");
        request.setTier("GOLD");
        request.setTagline("Best for serious seekers");
        request.setBenefits(List.of("  Priority support ", ""));
        request.setContactViews(50);
        request.setUnlimitedInterests(false);
        request.setProfileHighlight(true);
        request.setRecommended(true);
        request.setPrice(Money.of(new BigDecimal("800"), "INR"));
        request.setListPrice(Money.of(new BigDecimal("1000"), "INR"));

        SubscriptionPlanResponse response = subscriptionPlanService.create(request);

        assertThat(response.getTier()).isEqualTo("GOLD");
        assertThat(response.getBenefits()).containsExactly("Priority support");
        assertThat(response.getContactViews()).isEqualTo(50);
        assertThat(response.isUnlimitedInterests()).isFalse();
        assertThat(response.isRecommended()).isTrue();
        assertThat(response.getDiscountPercent()).isEqualTo(20);
    }

    @Test
    void updateChangesThePlanButItsOwnNameIsNotADuplicate() {
        SubscriptionPlan existing = SubscriptionPlan.builder().id("p1").name("Gold").price(new BigDecimal("500")).currency("INR")
                .durationDays(30).active(true).createdAt(Instant.now()).build();
        when(subscriptionPlanRepository.findById("p1")).thenReturn(Optional.of(existing));
        when(subscriptionPlanRepository.findByActiveTrue()).thenReturn(List.of(existing));
        when(subscriptionPlanRepository.save(any(SubscriptionPlan.class))).thenAnswer(inv -> inv.getArgument(0));
        CreateSubscriptionPlanRequest request = request("Gold");
        request.setPrice(Money.of(new BigDecimal("650"), "INR"));

        SubscriptionPlanResponse response = subscriptionPlanService.update("p1", request);

        assertThat(response.getPrice().value()).isEqualByComparingTo("650");
        assertThat(response.isActive()).isTrue();
    }

    @Test
    void updateRefusesANameAnotherActivePlanUses() {
        SubscriptionPlan existing = SubscriptionPlan.builder().id("p1").name("Gold").price(BigDecimal.TEN).active(true).build();
        SubscriptionPlan other = SubscriptionPlan.builder().id("p2").name("Platinum").price(BigDecimal.TEN).active(true).build();
        when(subscriptionPlanRepository.findById("p1")).thenReturn(Optional.of(existing));
        when(subscriptionPlanRepository.findByActiveTrue()).thenReturn(List.of(existing, other));

        assertThatThrownBy(() -> subscriptionPlanService.update("p1", request("platinum")))
                .isInstanceOf(DuplicateSubscriptionPlanException.class);
    }

    @Test
    void theSummaryCountsRunningMembersOfTheCallersOrganizationOnly() {
        SubscriptionPlan gold = SubscriptionPlan.builder().id("gold").name("Gold").price(BigDecimal.TEN).active(true).build();
        when(subscriptionPlanRepository.findAll()).thenReturn(List.of(gold));
        var soon = com.matrimonial.api.domain.Subscription.builder().planId("gold").profileId("mine").expiresAt(Instant.parse("2026-10-20T00:00:00Z")).build();
        var later = com.matrimonial.api.domain.Subscription.builder().planId("gold").profileId("mine-2").expiresAt(Instant.parse("2027-03-01T00:00:00Z")).build();
        var foreign = com.matrimonial.api.domain.Subscription.builder().planId("gold").profileId("theirs").expiresAt(Instant.parse("2027-03-01T00:00:00Z")).build();
        var expired = com.matrimonial.api.domain.Subscription.builder().planId("gold").profileId("mine-3").expiresAt(Instant.parse("2026-09-01T00:00:00Z")).build();
        when(subscriptionRepository.findByStatus(com.matrimonial.api.domain.DomainEnums.SubscriptionStatus.ACTIVE))
                .thenReturn(List.of(soon, later, foreign, expired));
        when(organizationVisibility.callerCanSeeProfileId("theirs")).thenReturn(false);
        when(organizationVisibility.callerCanSeeProfileId("mine")).thenReturn(true);
        when(organizationVisibility.callerCanSeeProfileId("mine-2")).thenReturn(true);

        var summary = subscriptionPlanService.summary();

        assertThat(summary.getActiveMembers()).isEqualTo(2);
        assertThat(summary.getExpiringSoon()).isEqualTo(1);
        assertThat(summary.getPerPlan().get(0).getActiveMembers()).isEqualTo(2);
    }
}
