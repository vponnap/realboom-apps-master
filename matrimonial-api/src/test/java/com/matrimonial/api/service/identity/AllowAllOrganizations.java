package com.matrimonial.api.service.identity;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.lenient;

/** An {@link OrganizationVisibility} for tests that are not about organizations: everyone is in the same one. */
public final class AllowAllOrganizations {

    private AllowAllOrganizations() {
    }

    public static OrganizationVisibility visibility() {
        OrganizationVisibility visibility = mock(OrganizationVisibility.class);
        lenient().when(visibility.canSee(any(), any())).thenReturn(true);
        lenient().when(visibility.sameOrganization(any(), any())).thenReturn(true);
        lenient().when(visibility.inTenant(any(), any())).thenReturn(true);
        lenient().when(visibility.callerCanSee(any())).thenReturn(true);
        lenient().when(visibility.callerCanSeeUser(any())).thenReturn(true);
        lenient().when(visibility.callerFranchiseAllows(any())).thenReturn(true);
        lenient().when(visibility.callerCanSeeProfileId(any())).thenReturn(true);
        lenient().when(visibility.keepVisible(any(), any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        return visibility;
    }
}
