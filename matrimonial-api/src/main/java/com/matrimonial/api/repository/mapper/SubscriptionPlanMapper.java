package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.repository.document.SubscriptionPlanDocument;
import org.springframework.stereotype.Component;

@Component
public class SubscriptionPlanMapper {

    public SubscriptionPlanDocument toDocument(SubscriptionPlan plan) {
        if (plan == null) {
            return null;
        }
        return SubscriptionPlanDocument.builder()
                .id(plan.getId())
                .name(plan.getName())
                .durationDays(plan.getDurationDays())
                .price(plan.getPrice())
                .currency(plan.getCurrency())
                .active(plan.isActive())
                .tenantId(plan.getTenantId())
                .tier(plan.getTier() == null ? null : plan.getTier().name())
                .tagline(plan.getTagline())
                .benefits(plan.getBenefits())
                .contactViews(plan.getContactViews())
                .unlimitedInterests(plan.isUnlimitedInterests())
                .premiumSearchFilters(plan.isPremiumSearchFilters())
                .profileHighlight(plan.isProfileHighlight())
                .relationshipManager(plan.isRelationshipManager())
                .recommended(plan.isRecommended())
                .sortOrder(plan.getSortOrder())
                .listPrice(plan.getListPrice())
                .createdAt(plan.getCreatedAt())
                .build();
    }

    public SubscriptionPlan toDomain(SubscriptionPlanDocument document) {
        if (document == null) {
            return null;
        }
        return SubscriptionPlan.builder()
                .id(document.getId())
                .name(document.getName())
                .durationDays(document.getDurationDays())
                .price(document.getPrice())
                .currency(document.getCurrency())
                .active(document.isActive())
                .tenantId(document.getTenantId())
                .tier(PlanEntitlementDefaults.tier(document.getTier()))
                .tagline(document.getTagline())
                .benefits(document.getBenefits() == null ? java.util.List.of() : document.getBenefits())
                .contactViews(PlanEntitlementDefaults.contactViews(document.getContactViews()))
                .unlimitedInterests(PlanEntitlementDefaults.flagDefaultingTrue(document.getUnlimitedInterests()))
                .premiumSearchFilters(PlanEntitlementDefaults.flagDefaultingTrue(document.getPremiumSearchFilters()))
                .profileHighlight(PlanEntitlementDefaults.flagDefaultingFalse(document.getProfileHighlight()))
                .relationshipManager(PlanEntitlementDefaults.flagDefaultingFalse(document.getRelationshipManager()))
                .recommended(PlanEntitlementDefaults.flagDefaultingFalse(document.getRecommended()))
                .sortOrder(document.getSortOrder() == null ? 0 : document.getSortOrder())
                .listPrice(document.getListPrice())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
