package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.dto.CreateSubscriptionPlanRequest;
import com.matrimonial.api.dto.SubscriptionPlanResponse;
import com.matrimonial.api.dto.SubscriptionPlanSummaryResponse;
import com.matrimonial.api.exception.DuplicateSubscriptionPlanException;
import com.matrimonial.api.exception.SubscriptionPlanNotFoundException;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ops-managed catalog of purchasable plans - soft-toggled active/inactive like PlatformConfigOption, never hard-deleted (existing Subscriptions reference a plan by id). */
@Service
@RequiredArgsConstructor
public class SubscriptionPlanService {

    static final int EXPIRING_SOON_DAYS = 14;

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final OrganizationVisibility organizationVisibility;
    private final PlanOwnership planOwnership;
    private final Clock clock;

    public SubscriptionPlanResponse create(CreateSubscriptionPlanRequest request) {
        rejectDuplicateActiveName(request.getName(), null);
        SubscriptionPlan plan = SubscriptionPlan.builder().active(true).createdAt(Instant.now()).tenantId(planOwnership.ownerForNewPlan()).build();
        apply(plan, request);
        return toResponse(subscriptionPlanRepository.save(plan));
    }

    /** Changes a plan for future purchases; members already on it keep their subscription and its end date. */
    public SubscriptionPlanResponse update(String id, CreateSubscriptionPlanRequest request) {
        SubscriptionPlan plan = findChangeableOrThrow(id);
        boolean staysActive = request.getActive() == null ? plan.isActive() : request.getActive();
        if (staysActive) {
            rejectDuplicateActiveName(request.getName(), id);
        }
        apply(plan, request);
        plan.setActive(staysActive);
        return toResponse(subscriptionPlanRepository.save(plan));
    }

    public Page<SubscriptionPlanResponse> listAll(Pageable pageable) {
        List<SubscriptionPlanResponse> all = subscriptionPlanRepository.findAll().stream()
                .filter(planOwnership::canSee).sorted(PLAN_ORDER).map(this::toResponse).toList();
        return InMemoryPaginator.paginate(all, pageable, (a, b) -> 0);
    }

    public Page<SubscriptionPlanResponse> listActive(Pageable pageable) {
        List<SubscriptionPlanResponse> active = subscriptionPlanRepository.findByActiveTrue().stream()
                .filter(planOwnership::canSee).sorted(PLAN_ORDER).map(this::toResponse).toList();
        return InMemoryPaginator.paginate(active, pageable, (a, b) -> 0);
    }

    public SubscriptionPlanResponse deactivate(String id) {
        SubscriptionPlan plan = findChangeableOrThrow(id);
        plan.setActive(false);
        return toResponse(subscriptionPlanRepository.save(plan));
    }

    public SubscriptionPlanResponse activate(String id) {
        SubscriptionPlan plan = findChangeableOrThrow(id);
        rejectDuplicateActiveName(plan.getName(), id);
        plan.setActive(true);
        return toResponse(subscriptionPlanRepository.save(plan));
    }

    /** Plan and member figures for the Ops screen; members are counted within the caller's own organization. */
    public SubscriptionPlanSummaryResponse summary() {
        List<SubscriptionPlan> plans = subscriptionPlanRepository.findAll().stream().filter(planOwnership::canSee).toList();
        Instant now = clock.instant();
        Instant soon = now.plus(Duration.ofDays(EXPIRING_SOON_DAYS));
        Map<String, int[]> perPlan = new LinkedHashMap<>();
        plans.forEach(plan -> perPlan.put(plan.getId(), new int[2]));
        int members = 0;
        int expiring = 0;
        for (Subscription subscription : subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE)) {
            if (!subscription.getExpiresAt().isAfter(now) || !organizationVisibility.callerCanSeeProfileId(subscription.getProfileId())) {
                continue;
            }
            members++;
            boolean endsSoon = !subscription.getExpiresAt().isAfter(soon);
            if (endsSoon) {
                expiring++;
            }
            int[] counts = perPlan.computeIfAbsent(subscription.getPlanId(), key -> new int[2]);
            counts[0]++;
            if (endsSoon) {
                counts[1]++;
            }
        }
        List<SubscriptionPlanSummaryResponse.PlanMembers> rows = new ArrayList<>();
        perPlan.forEach((planId, counts) -> rows.add(SubscriptionPlanSummaryResponse.PlanMembers.builder()
                .planId(planId).activeMembers(counts[0]).expiringSoon(counts[1]).build()));
        return SubscriptionPlanSummaryResponse.builder()
                .totalPlans(plans.size())
                .activePlans((int) plans.stream().filter(SubscriptionPlan::isActive).count())
                .activeMembers(members)
                .expiringSoon(expiring)
                .expiringWithinDays(EXPIRING_SOON_DAYS)
                .perPlan(rows)
                .build();
    }

    SubscriptionPlan findActiveOrThrow(String id) {
        SubscriptionPlan plan = findByIdOrThrow(id);
        if (!plan.isActive() || !planOwnership.canSee(plan)) {
            throw new SubscriptionPlanNotFoundException();
        }
        return plan;
    }

    /** Unlike findActiveOrThrow, doesn't require the plan to still be active - used to fulfil a purchase against a plan that was deactivated after the purchase was made. */
    SubscriptionPlan findByIdOrThrow(String id) {
        return subscriptionPlanRepository.findById(id).orElseThrow(SubscriptionPlanNotFoundException::new);
    }

    /** A plan the caller sees and may change: another organization's plan is not found, a shared one is read-only. */
    private SubscriptionPlan findChangeableOrThrow(String id) {
        SubscriptionPlan plan = findByIdOrThrow(id);
        if (!planOwnership.canSee(plan)) {
            throw new SubscriptionPlanNotFoundException();
        }
        if (!planOwnership.canChange(plan)) {
            throw new com.matrimonial.api.exception.SubscriptionPlanReadOnlyException();
        }
        return plan;
    }

    /** Lowest sort order first, then the cheaper plan. */
    private static final Comparator<SubscriptionPlan> PLAN_ORDER = Comparator
            .comparingInt(SubscriptionPlan::getSortOrder)
            .thenComparing(SubscriptionPlan::getPrice)
            .thenComparing(SubscriptionPlan::getName, String.CASE_INSENSITIVE_ORDER);

    private void rejectDuplicateActiveName(String name, String exceptId) {
        boolean duplicate = subscriptionPlanRepository.findByActiveTrue().stream()
                .filter(planOwnership::canSee)
                .anyMatch(plan -> (exceptId == null || !exceptId.equals(plan.getId())) && plan.getName().equalsIgnoreCase(name.trim()));
        if (duplicate) {
            throw new DuplicateSubscriptionPlanException();
        }
    }

    /** Copies the request onto the plan; an entitlement left out grants what every subscription always did. */
    private static void apply(SubscriptionPlan plan, CreateSubscriptionPlanRequest request) {
        plan.setName(request.getName().trim());
        plan.setDurationDays(request.getDurationDays());
        plan.setPrice(request.getPrice().value());
        plan.setCurrency(request.getPrice().code());
        plan.setTier(request.getTier() == null || request.getTier().isBlank() ? null : DomainEnums.PlanTier.valueOf(request.getTier()));
        plan.setTagline(request.getTagline() == null || request.getTagline().isBlank() ? null : request.getTagline().trim());
        plan.setBenefits(request.getBenefits() == null ? List.of() : request.getBenefits().stream().map(String::trim).filter(line -> !line.isEmpty()).toList());
        plan.setContactViews(request.getContactViews() == null ? -1 : request.getContactViews());
        plan.setUnlimitedInterests(request.getUnlimitedInterests() == null || request.getUnlimitedInterests());
        plan.setPremiumSearchFilters(request.getPremiumSearchFilters() == null || request.getPremiumSearchFilters());
        plan.setProfileHighlight(Boolean.TRUE.equals(request.getProfileHighlight()));
        plan.setRelationshipManager(Boolean.TRUE.equals(request.getRelationshipManager()));
        plan.setRecommended(Boolean.TRUE.equals(request.getRecommended()));
        plan.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
        plan.setListPrice(Money.valueOf(request.getListPrice()));
    }

    private SubscriptionPlanResponse toResponse(SubscriptionPlan plan) {
        return SubscriptionPlanResponse.builder()
                .id(plan.getId())
                .name(plan.getName())
                .durationDays(plan.getDurationDays())
                .price(Money.ofNullable(plan.getPrice(), plan.getCurrency()))
                .active(plan.isActive())
                .tier(plan.getTier() == null ? null : plan.getTier().name())
                .tagline(plan.getTagline())
                .benefits(plan.getBenefits() == null ? List.of() : plan.getBenefits())
                .contactViews(plan.getContactViews())
                .unlimitedInterests(plan.isUnlimitedInterests())
                .premiumSearchFilters(plan.isPremiumSearchFilters())
                .profileHighlight(plan.isProfileHighlight())
                .relationshipManager(plan.isRelationshipManager())
                .recommended(plan.isRecommended())
                .sortOrder(plan.getSortOrder())
                .listPrice(Money.ofNullable(plan.getListPrice(), plan.getCurrency()))
                .discountPercent(discountPercent(plan))
                .shared(plan.getTenantId() == null)
                .editable(planOwnership.canChange(plan))
                .build();
    }

    static Integer discountPercent(SubscriptionPlan plan) {
        BigDecimal list = plan.getListPrice();
        if (list == null || list.signum() <= 0 || plan.getPrice() == null || list.compareTo(plan.getPrice()) <= 0) {
            return null;
        }
        return list.subtract(plan.getPrice()).multiply(BigDecimal.valueOf(100)).divide(list, 0, RoundingMode.HALF_UP).intValue();
    }
}
