package com.rider.onboardingservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.franchise.DriverFranchise;
import com.rider.onboardingservice.integration.franchise.FranchiseDriverClient;
import com.rider.onboardingservice.integration.franchise.FranchiseOption;
import com.rider.onboardingservice.security.AuthPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Organization and franchise of a driver submission: from UAM or the token, never the body; franchise checked with Franchise. */
class DriverPlacementServiceTest {

    private static final FranchiseOption HYD = new FranchiseOption("f-1", "HYD1", "Hyd One", "c-1", "Hyderabad");

    private SubmissionOrganizationResolver organizations;
    private FranchiseDriverClient franchises;
    private OnboardingSubmissionService submissions;
    private DriverPlacementService placement;

    @BeforeEach
    void setUp() {
        organizations = mock(SubmissionOrganizationResolver.class);
        franchises = mock(FranchiseDriverClient.class);
        submissions = mock(OnboardingSubmissionService.class);
        placement = new DriverPlacementService(organizations, franchises, submissions);
    }

    private static AuthPrincipal staff(String tenantId) {
        return new AuthPrincipal("staff-1", "ADMIN", tenantId);
    }

    // ---- public options ----

    @Test
    void applicantsSeeTheFranchisesOfTheOrganizationUamResolved() {
        when(organizations.resolveForFranchiseOptions("DRIVER", "CITYCABS")).thenReturn("org-a");
        when(franchises.driverFranchiseOptions("org-a")).thenReturn(List.of(HYD));

        assertEquals(List.of(HYD), placement.publicFranchiseOptions("DRIVER", "CITYCABS"));
    }

    @Test
    void noEligibleOrganizationMeansNoFranchisesAndFranchiseIsNotAsked() {
        assertEquals(List.of(), placement.publicFranchiseOptions("DRIVER", null));
        verifyNoInteractions(franchises);
    }

    @Test
    void aTypeOutsideTheRiderApplicationHasNoFranchiseOptions() {
        for (String type : List.of("MATRIMONY_MEMBER", "CUSTOMER")) {
            OnboardingException e = assertThrows(OnboardingException.class, () -> placement.publicFranchiseOptions(type, null));
            assertEquals(DriverPlacementConstants.MSG_TYPE_NOT_DRIVER, e.getMessage());
        }
        verifyNoInteractions(organizations, franchises);
    }

    // ---- franchise chosen with a public submission ----

    @Test
    void aValidFranchiseOfTheOrganizationIsAccepted() {
        when(franchises.driverFranchise("org-a", "f-1")).thenReturn(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "o-1")));

        assertEquals("f-1", placement.validatedFranchise("DRIVER", "org-a", " f-1 "));
        assertNull(placement.validatedFranchise("DRIVER", "org-a", " "));
    }

    @Test
    void anotherOrganizationsOrAnInactiveFranchiseIsRefused() {
        // Franchise answers found=false for organization A when f-b belongs to organization B (or is inactive).
        when(franchises.driverFranchise("org-a", "f-b")).thenReturn(Optional.empty());

        OnboardingException e = assertThrows(OnboardingException.class, () -> placement.validatedFranchise("DRIVER", "org-a", "f-b"));
        assertEquals(DriverPlacementConstants.MSG_FRANCHISE_NOT_AVAILABLE, e.getMessage());
    }

    @Test
    void aFranchiseWithoutAnOrganizationOrOnAnotherTypeOrMalformedIsRefusedWithoutAskingFranchise() {
        assertEquals(DriverPlacementConstants.MSG_FRANCHISE_NEEDS_ORGANIZATION,
                assertThrows(OnboardingException.class, () -> placement.validatedFranchise("DRIVER", null, "f-1")).getMessage());
        assertEquals(DriverPlacementConstants.MSG_TYPE_NOT_DRIVER,
                assertThrows(OnboardingException.class, () -> placement.validatedFranchise("MATRIMONY_MEMBER", "org-a", "f-1")).getMessage());
        assertEquals(DriverPlacementConstants.MSG_FRANCHISE_INVALID,
                assertThrows(OnboardingException.class, () -> placement.validatedFranchise("DRIVER", "org-a", "f/../1")).getMessage());
        verifyNoInteractions(franchises);
    }

    @Test
    void aFranchiseThatCannotAnswerIsAnOutageNeverADroppedChoice() {
        when(franchises.driverFranchise(any(), any())).thenThrow(
                new DownstreamUnavailableException("franchise", DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThrows(DownstreamUnavailableException.class, () -> placement.validatedFranchise("DRIVER", "org-a", "f-1"));
    }

    // ---- staff ----

    @Test
    void staffSeeAndUseTheirTokenOrganization() {
        when(franchises.driverFranchiseOptions("org-a")).thenReturn(List.of(HYD));
        when(franchises.driverFranchise("org-a", "f-1")).thenReturn(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "o-1")));
        SubmissionResponse created = SubmissionResponse.builder().id("s-1").build();
        when(submissions.create("DRIVER", null, "org-a", "f-1")).thenReturn(created);

        assertEquals(List.of(HYD), placement.staffFranchiseOptions(staff("org-a")));
        assertSame(created, placement.createForStaff(staff("org-a"), "f-1"));
    }

    @Test
    void staffMayOnboardACompanyRunDriver() {
        placement.createForStaff(staff("org-a"), null);

        verify(submissions).create("DRIVER", null, "org-a", null);
        verifyNoInteractions(franchises);
    }

    @Test
    void aSessionWithoutAnOrganizationIsRefused() {
        for (AuthPrincipal caller : java.util.Arrays.asList(null, staff(null), staff(" "))) {
            assertEquals(DriverPlacementConstants.MSG_NO_ORGANIZATION,
                    assertThrows(OnboardingException.class, () -> placement.staffFranchiseOptions(caller)).getMessage());
            assertThrows(OnboardingException.class, () -> placement.createForStaff(caller, "f-1"));
            assertThrows(OnboardingException.class, () -> placement.createForOwner(caller, "f-1"));
        }
        verifyNoInteractions(franchises, submissions);
    }

    @Test
    void staffOfOrganizationACannotUseAFranchiseOfOrganizationB() {
        when(franchises.driverFranchise("org-a", "f-of-b")).thenReturn(Optional.empty());

        assertThrows(OnboardingException.class, () -> placement.createForStaff(staff("org-a"), "f-of-b"));
        verifyNoInteractions(submissions);
    }

    // ---- franchise owner ----

    @Test
    void anOwnerOnboardsIntoTheirOwnFranchise() {
        when(franchises.driverFranchise("org-a", "f-1")).thenReturn(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "owner-1")));

        placement.createForOwner(new AuthPrincipal("owner-1", "FRANCHISE_OWNER", "org-a"), "f-1");

        verify(submissions).create("DRIVER", null, "org-a", "f-1");
    }

    @Test
    void someoneElsesFranchiseOrOneOfAnotherOrganizationIsNotFound() {
        when(franchises.driverFranchise("org-a", "f-1")).thenReturn(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "owner-1")));
        when(franchises.driverFranchise("org-a", "f-of-b")).thenReturn(Optional.empty());

        NotFoundException notOwner = assertThrows(NotFoundException.class,
                () -> placement.createForOwner(new AuthPrincipal("owner-2", "FRANCHISE_OWNER", "org-a"), "f-1"));
        assertEquals(DriverPlacementConstants.MSG_FRANCHISE_NOT_FOUND, notOwner.getMessage());
        assertThrows(NotFoundException.class,
                () -> placement.createForOwner(new AuthPrincipal("owner-1", "FRANCHISE_OWNER", "org-a"), "f-of-b"));
        assertThrows(NotFoundException.class,
                () -> placement.createForOwner(new AuthPrincipal(null, "FRANCHISE_OWNER", "org-a"), "f-1"));
        verifyNoInteractions(submissions);
    }

    @Test
    void anOwnerMustNameTheFranchise() {
        assertEquals(DriverPlacementConstants.MSG_FRANCHISE_REQUIRED, assertThrows(OnboardingException.class,
                () -> placement.createForOwner(new AuthPrincipal("owner-1", "FRANCHISE_OWNER", "org-a"), " ")).getMessage());
        verifyNoInteractions(franchises, submissions);
    }
}
