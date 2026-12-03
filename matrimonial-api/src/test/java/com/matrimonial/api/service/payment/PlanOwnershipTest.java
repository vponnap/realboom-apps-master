package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanOwnershipTest {

    private final OrganizationVisibility visibility = mock(OrganizationVisibility.class);
    private final PlanOwnership ownership = new PlanOwnership(visibility);

    PlanOwnershipTest() {
        ReflectionTestUtils.setField(ownership, "platformOrganizationId", "default");
    }

    private static SubscriptionPlan plan(String tenant) {
        return SubscriptionPlan.builder().id("p").tenantId(tenant).build();
    }

    private void callerIn(String tenant) {
        when(visibility.restrictedTenant()).thenReturn(Optional.of(tenant));
    }

    @Test
    void aSharedPlanIsSeenByEveryOrganizationButChangedOnlyByThePlatformOrganization() {
        callerIn("org-a");
        assertThat(ownership.canSee(plan(null))).isTrue();
        assertThat(ownership.canChange(plan(null))).isFalse();

        callerIn("default");
        assertThat(ownership.canSee(plan(null))).isTrue();
        assertThat(ownership.canChange(plan(null))).isTrue();
    }

    @Test
    void anOrganizationsOwnPlanIsInvisibleToAnotherOrganization() {
        callerIn("org-b");

        assertThat(ownership.canSee(plan("org-a"))).isFalse();
        assertThat(ownership.canChange(plan("org-a"))).isFalse();

        callerIn("org-a");
        assertThat(ownership.canSee(plan("org-a"))).isTrue();
        assertThat(ownership.canChange(plan("org-a"))).isTrue();
    }

    @Test
    void aTrustedServiceIsNotLimited() {
        when(visibility.restrictedTenant()).thenReturn(Optional.empty());

        assertThat(ownership.canSee(plan("org-a"))).isTrue();
        assertThat(ownership.canChange(plan(null))).isTrue();
    }

    @Test
    void aNewPlanBelongsToTheCallersOrganizationOrIsSharedWhenThePlatformOrganizationMakesIt() {
        callerIn("org-a");
        assertThat(ownership.ownerForNewPlan()).isEqualTo("org-a");

        callerIn("default");
        assertThat(ownership.ownerForNewPlan()).isNull();

        callerIn("");
        assertThat(ownership.ownerForNewPlan()).isNull();
    }
}
