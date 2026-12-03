package com.rider.onboardingservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.integration.provisioning.SelfSignupOrganizationClient;
import com.rider.onboardingservice.integration.provisioning.SelfSignupOrganizationClient.EligibleOrganization;
import com.rider.onboardingservice.integration.provisioning.SelfSignupOrganizationConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The applicant names an organization by public code; the stamped id always comes from UAM. */
class SubmissionOrganizationResolverTest {

    private static final String TYPE = ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE;
    private static final String APP = ApplicationProvisioningConstants.MATRIMONY_APPLICATION_CODE;

    private SelfSignupOrganizationClient uam;
    private SubmissionOrganizationResolver resolver;

    @BeforeEach
    void setUp() {
        uam = mock(SelfSignupOrganizationClient.class);
        resolver = new SubmissionOrganizationResolver(uam);
    }

    private static EligibleOrganization org(String id, String code) {
        return new EligibleOrganization(id, code, code);
    }

    @Test
    void aValidCodeIsResolvedToTheIdUamReturns() {
        when(uam.resolve(APP, "ACME")).thenReturn(Optional.of(org("t-acme", "ACME")));

        assertEquals("t-acme", resolver.resolveTenantId(TYPE, " ACME "));
    }

    @Test
    void anUnknownOrIneligibleCodeIsRefusedWithAClearMessage() {
        when(uam.resolve(APP, "NOPE")).thenReturn(Optional.empty());

        OnboardingException e = assertThrows(OnboardingException.class, () -> resolver.resolveTenantId(TYPE, "NOPE"));
        assertEquals(SelfSignupOrganizationConstants.MSG_CODE_NOT_ELIGIBLE, e.getMessage());
    }

    @Test
    void aMalformedCodeIsRefusedWithoutCallingUam() {
        assertThrows(OnboardingException.class, () -> resolver.resolveTenantId(TYPE, "bad code!"));
        assertThrows(OnboardingException.class, () -> resolver.resolveTenantId(TYPE, "x".repeat(80)));
        verifyNoInteractions(uam);
    }

    @Test
    void anOutageWhileResolvingIsNeverTurnedIntoTheDefault() {
        when(uam.resolve(APP, "ACME")).thenThrow(
                new DownstreamUnavailableException("uam", DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThrows(DownstreamUnavailableException.class, () -> resolver.resolveTenantId(TYPE, "ACME"));
    }

    @Test
    void noCodeWithMoreThanOneEligibleOrganizationIsRefused() {
        when(uam.eligible(APP)).thenReturn(List.of(org("a", "A"), org("b", "B")));

        OnboardingException e = assertThrows(OnboardingException.class, () -> resolver.resolveTenantId(TYPE, null));
        assertEquals(SelfSignupOrganizationConstants.MSG_CODE_REQUIRED, e.getMessage());
        assertThrows(OnboardingException.class, () -> resolver.resolveTenantId(TYPE, "  "));
    }

    @Test
    void noCodeWithOneOrNoEligibleOrganizationKeepsTheDefaultBehaviour() {
        when(uam.eligible(APP)).thenReturn(List.of(org("a", "A")));
        assertNull(resolver.resolveTenantId(TYPE, null));

        when(uam.eligible(APP)).thenReturn(List.of());
        assertNull(resolver.resolveTenantId(TYPE, ""));
        verify(uam, never()).resolve(APP, "A");
    }

    @Test
    void anOutageWhileCheckingTheChoiceIsNeverTurnedIntoTheDefault() {
        when(uam.eligible(APP)).thenThrow(
                new DownstreamUnavailableException("uam", DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));

        assertThrows(DownstreamUnavailableException.class, () -> resolver.resolveTenantId(TYPE, null));
    }

    @Test
    void aTypeWithNoApplicationTakesNoChoiceAndNeverCallsUam() {
        assertNull(resolver.resolveTenantId("CUSTOMER", null));
        OnboardingException e = assertThrows(OnboardingException.class, () -> resolver.resolveTenantId("CUSTOMER", "ACME"));
        assertEquals(SelfSignupOrganizationConstants.MSG_CODE_NOT_SUPPORTED, e.getMessage());
        assertNull(resolver.resolveForFranchiseOptions("CUSTOMER", null));
        verifyNoInteractions(uam);
    }

    @Test
    void aDriversOrganizationCodeIsResolvedByUamForTheRiderApplication() {
        when(uam.resolve(ApplicationProvisioningConstants.RIDER_APPLICATION_CODE, "CITYCABS"))
                .thenReturn(Optional.of(org("t-cc", "CITYCABS")));

        assertEquals("t-cc", resolver.resolveTenantId("DRIVER", "CITYCABS"));
    }

    @Test
    void franchiseOptionsUseTheOnlyEligibleOrganizationWhenNoCodeIsGiven() {
        when(uam.eligible(ApplicationProvisioningConstants.RIDER_APPLICATION_CODE)).thenReturn(List.of(org("t-only", "ONLY")));
        assertEquals("t-only", resolver.resolveForFranchiseOptions("DRIVER", null));

        when(uam.eligible(ApplicationProvisioningConstants.RIDER_APPLICATION_CODE)).thenReturn(List.of());
        assertNull(resolver.resolveForFranchiseOptions("DRIVER", " "));

        when(uam.eligible(ApplicationProvisioningConstants.RIDER_APPLICATION_CODE)).thenReturn(List.of(org("a", "A"), org("b", "B")));
        OnboardingException e = assertThrows(OnboardingException.class, () -> resolver.resolveForFranchiseOptions("DRIVER", null));
        assertEquals(SelfSignupOrganizationConstants.MSG_CODE_REQUIRED, e.getMessage());
    }

    @Test
    void franchiseOptionsResolveAGivenCodeLikeCreate() {
        when(uam.resolve(ApplicationProvisioningConstants.RIDER_APPLICATION_CODE, "CITYCABS"))
                .thenReturn(Optional.of(org("t-cc", "CITYCABS")));
        assertEquals("t-cc", resolver.resolveForFranchiseOptions("DRIVER", " CITYCABS "));

        assertThrows(OnboardingException.class, () -> resolver.resolveForFranchiseOptions("DRIVER", "NOPE"));
        assertThrows(OnboardingException.class, () -> resolver.resolveForFranchiseOptions("DRIVER", "bad code!"));
    }
}
