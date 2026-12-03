package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Plans belong to an organization. A plan with no organization is shared: every organization sees it, but only the platform
 * organization (and trusted services) change it, because changing it changes it for everyone. An organization's own plans are
 * seen and changed by that organization only.
 */
@Component
@RequiredArgsConstructor
public class PlanOwnership {

    private final OrganizationVisibility organizationVisibility;

    /** Id of the platform organization, whose staff manage the shared plans. */
    @Value("${app.tenancy.platform-organization-id:default}")
    private String platformOrganizationId;

    /** True when the caller may see the plan: it is shared, or belongs to the caller's organization. */
    public boolean canSee(SubscriptionPlan plan) {
        var restricted = organizationVisibility.restrictedTenant();
        return restricted.isEmpty() || plan.getTenantId() == null || Objects.equals(restricted.get(), plan.getTenantId());
    }

    /** True when the caller may change the plan. */
    public boolean canChange(SubscriptionPlan plan) {
        var restricted = organizationVisibility.restrictedTenant();
        if (restricted.isEmpty()) {
            return true;
        }
        if (plan.getTenantId() == null) {
            return restricted.get().isEmpty() || restricted.get().equals(platformOrganizationId);
        }
        return restricted.get().equals(plan.getTenantId());
    }

    /** The owner of a plan the caller creates: the caller's organization, or none (shared) for the platform organization. */
    public String ownerForNewPlan() {
        var restricted = organizationVisibility.restrictedTenant();
        if (restricted.isEmpty() || restricted.get().isEmpty() || restricted.get().equals(platformOrganizationId)) {
            return null;
        }
        return restricted.get();
    }
}
