package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.repository.mapper.PlanEntitlementDefaults;
import org.springframework.stereotype.Component;

@Component
class SubscriptionPlanEntityMapper {

    SubscriptionPlanEntity toEntity(SubscriptionPlan plan) {
        if (plan == null) {
            return null;
        }
        return SubscriptionPlanEntity.builder()
                .id(plan.getId())
                .name(plan.getName())
                .durationDays(plan.getDurationDays())
                .price(plan.getPrice())
                .currency(plan.getCurrency())
                .active(plan.isActive())
                .tenantId(plan.getTenantId())
                .tier(plan.getTier() == null ? null : plan.getTier().name())
                .tagline(plan.getTagline())
                .benefits(PlanEntitlementDefaults.joinBenefits(plan.getBenefits()))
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

    SubscriptionPlan toDomain(SubscriptionPlanEntity entity) {
        if (entity == null) {
            return null;
        }
        return SubscriptionPlan.builder()
                .id(entity.getId())
                .name(entity.getName())
                .durationDays(entity.getDurationDays())
                .price(entity.getPrice())
                .currency(entity.getCurrency())
                .active(entity.isActive())
                .tenantId(entity.getTenantId())
                .tier(PlanEntitlementDefaults.tier(entity.getTier()))
                .tagline(entity.getTagline())
                .benefits(PlanEntitlementDefaults.splitBenefits(entity.getBenefits()))
                .contactViews(PlanEntitlementDefaults.contactViews(entity.getContactViews()))
                .unlimitedInterests(PlanEntitlementDefaults.flagDefaultingTrue(entity.getUnlimitedInterests()))
                .premiumSearchFilters(PlanEntitlementDefaults.flagDefaultingTrue(entity.getPremiumSearchFilters()))
                .profileHighlight(PlanEntitlementDefaults.flagDefaultingFalse(entity.getProfileHighlight()))
                .relationshipManager(PlanEntitlementDefaults.flagDefaultingFalse(entity.getRelationshipManager()))
                .recommended(PlanEntitlementDefaults.flagDefaultingFalse(entity.getRecommended()))
                .sortOrder(entity.getSortOrder() == null ? 0 : entity.getSortOrder())
                .listPrice(entity.getListPrice())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
