package com.rider.onboardingservice.controller;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.GlobalExceptionHandler;
import com.rider.onboardingservice.integration.franchise.DriverFranchise;
import com.rider.onboardingservice.integration.franchise.FranchiseDriverClient;
import com.rider.onboardingservice.integration.franchise.FranchiseOption;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.security.TenantAccessConstants;
import com.rider.onboardingservice.service.DriverPlacementService;
import com.rider.onboardingservice.service.OnboardingDocumentService;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import com.rider.onboardingservice.service.OnboardingSubmissionService;
import com.rider.onboardingservice.service.SubmissionOrganizationResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The franchise-options and driver-submission endpoints, through MockMvc with the real placement rules. */
class DriverPlacementControllersTest {

    private static final FranchiseOption HYD = new FranchiseOption("f-1", "HYD1", "Hyd One", "c-1", "Hyderabad");
    private static final String ADMIN = TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE;

    private SubmissionOrganizationResolver organizations;
    private FranchiseDriverClient franchises;
    private OnboardingSubmissionService submissions;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        organizations = mock(SubmissionOrganizationResolver.class);
        franchises = mock(FranchiseDriverClient.class);
        submissions = mock(OnboardingSubmissionService.class);
        DriverPlacementService placement = new DriverPlacementService(organizations, franchises, submissions);
        OnboardingRuntimeController runtime = new OnboardingRuntimeController(mock(OnboardingSchemaService.class), submissions,
                mock(OnboardingDocumentService.class), organizations);
        ReflectionTestUtils.setField(runtime, "driverPlacement", placement);
        mvc = MockMvcBuilders.standaloneSetup(new DriverFranchiseOptionsController(placement),
                        new AdminDriverPlacementController(placement), runtime)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(submissions.create(anyString(), any(), anyString(), any()))
                .thenReturn(SubmissionResponse.builder().id("s-1").typeCode("DRIVER").tenantId("org-a").franchiseId("f-1").build());
    }

    // ---- public ----

    @Test
    void anApplicantListsTheFranchisesOfTheChosenOrganizationWithPublicDataOnly() throws Exception {
        when(organizations.resolveForFranchiseOptions("DRIVER", "CITYCABS")).thenReturn("org-a");
        when(franchises.driverFranchiseOptions("org-a")).thenReturn(List.of(HYD));

        mvc.perform(get("/api/v1/onboarding/driver/franchise-options").param("organizationCode", "CITYCABS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].franchiseId").value("f-1"))
                .andExpect(jsonPath("$.data[0].cityName").value("Hyderabad"))
                .andExpect(jsonPath("$.data[0].ownerUserId").doesNotExist());
    }

    @Test
    void aNonDriverTypeIs400AndAFranchiseOutageIs503() throws Exception {
        mvc.perform(get("/api/v1/onboarding/matrimony_member/franchise-options")).andExpect(status().isBadRequest());

        when(organizations.resolveForFranchiseOptions("DRIVER", null)).thenReturn("org-a");
        when(franchises.driverFranchiseOptions("org-a")).thenThrow(
                new DownstreamUnavailableException("franchise", DownstreamUnavailableException.Reason.FAILED, null));
        mvc.perform(get("/api/v1/onboarding/DRIVER/franchise-options")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void aPublicSubmissionKeepsAConfirmedFranchise() throws Exception {
        when(organizations.resolveTenantId("DRIVER", "CITYCABS")).thenReturn("org-a");
        when(franchises.driverFranchise("org-a", "f-1")).thenReturn(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "o-1")));

        mvc.perform(post("/api/v1/onboarding/driver/submissions").contentType("application/json")
                        .content("{\"organizationCode\":\"CITYCABS\",\"franchiseId\":\"f-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.franchiseId").value("f-1"));
        verify(submissions).create("DRIVER", null, "org-a", "f-1");
    }

    @Test
    void aPublicSubmissionWithAForeignFranchiseIs400AndCreatesNothing() throws Exception {
        when(organizations.resolveTenantId("DRIVER", "CITYCABS")).thenReturn("org-a");
        when(franchises.driverFranchise("org-a", "f-of-b")).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/onboarding/driver/submissions").contentType("application/json")
                        .content("{\"organizationCode\":\"CITYCABS\",\"franchiseId\":\"f-of-b\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(submissions);
    }

    @Test
    void aPublicSubmissionWithAFranchiseButNoOrganizationIs400() throws Exception {
        mvc.perform(post("/api/v1/onboarding/driver/submissions").contentType("application/json")
                        .content("{\"franchiseId\":\"f-1\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(franchises, submissions);
    }

    @Test
    void aPublicSubmissionIs503WhenFranchiseIsDown() throws Exception {
        when(organizations.resolveTenantId("DRIVER", "CITYCABS")).thenReturn("org-a");
        when(franchises.driverFranchise("org-a", "f-1")).thenThrow(
                new DownstreamUnavailableException("franchise", DownstreamUnavailableException.Reason.TIMEOUT, null));

        mvc.perform(post("/api/v1/onboarding/driver/submissions").contentType("application/json")
                        .content("{\"organizationCode\":\"CITYCABS\",\"franchiseId\":\"f-1\"}"))
                .andExpect(status().isServiceUnavailable());
        verifyNoInteractions(submissions);
    }

    // ---- staff ----

    @Test
    void staffOptionsAndSubmissionsUseTheTokenOrganization() throws Exception {
        when(franchises.driverFranchiseOptions("org-a")).thenReturn(List.of(HYD));
        when(franchises.driverFranchise("org-a", "f-1")).thenReturn(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "o-1")));
        AuthPrincipal staff = new AuthPrincipal("staff-1", "ADMIN", "org-a");

        mvc.perform(get("/api/v1/onboarding/admin/driver-franchise-options").requestAttr(ADMIN, staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("HYD1"));
        mvc.perform(post("/api/v1/onboarding/admin/driver-submissions").requestAttr(ADMIN, staff)
                        .contentType("application/json").content("{\"franchiseId\":\"f-1\",\"tenantId\":\"org-b\"}"))
                .andExpect(status().isCreated());
        verify(submissions).create("DRIVER", null, "org-a", "f-1");
    }

    @Test
    void staffMayOnboardWithoutABody() throws Exception {
        mvc.perform(post("/api/v1/onboarding/admin/driver-submissions")
                        .requestAttr(ADMIN, new AuthPrincipal("staff-1", "ADMIN", "org-a")))
                .andExpect(status().isCreated());
        verify(submissions).create("DRIVER", null, "org-a", null);
    }

    @Test
    void aSessionWithoutAnOrganizationIs400() throws Exception {
        AuthPrincipal noOrg = new AuthPrincipal("staff-1", "ADMIN", null);

        mvc.perform(get("/api/v1/onboarding/admin/driver-franchise-options").requestAttr(ADMIN, noOrg))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/onboarding/admin/driver-submissions").requestAttr(ADMIN, noOrg)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(franchises, submissions);
    }

    @Test
    void staffOfOrganizationACannotPlaceADriverInOrganizationBsFranchise() throws Exception {
        when(franchises.driverFranchise("org-a", "f-of-b")).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/onboarding/admin/driver-submissions")
                        .requestAttr(ADMIN, new AuthPrincipal("staff-1", "ADMIN", "org-a"))
                        .contentType("application/json").content("{\"franchiseId\":\"f-of-b\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(submissions);
    }

    // ---- owner ----

    @Test
    void anOwnerOnboardsIntoTheirOwnFranchiseOnly() throws Exception {
        when(franchises.driverFranchise("org-a", "f-1")).thenReturn(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "owner-1")));

        mvc.perform(post("/api/v1/onboarding/admin/franchise-driver-submissions")
                        .requestAttr(ADMIN, new AuthPrincipal("owner-2", "FRANCHISE_OWNER", "org-a"))
                        .contentType("application/json").content("{\"franchiseId\":\"f-1\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Franchise not found"));
        verifyNoInteractions(submissions);

        mvc.perform(post("/api/v1/onboarding/admin/franchise-driver-submissions")
                        .requestAttr(ADMIN, new AuthPrincipal("owner-1", "FRANCHISE_OWNER", "org-a"))
                        .contentType("application/json").content("{\"franchiseId\":\"f-1\"}"))
                .andExpect(status().isCreated());
        verify(submissions).create("DRIVER", null, "org-a", "f-1");
    }

    @Test
    void anOwnerWithoutAFranchiseIdIs400() throws Exception {
        mvc.perform(post("/api/v1/onboarding/admin/franchise-driver-submissions")
                        .requestAttr(ADMIN, new AuthPrincipal("owner-1", "FRANCHISE_OWNER", "org-a"))
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(franchises, submissions);
    }
}
