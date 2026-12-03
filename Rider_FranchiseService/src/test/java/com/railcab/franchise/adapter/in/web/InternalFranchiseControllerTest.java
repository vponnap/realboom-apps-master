package com.railcab.franchise.adapter.in.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;

/** The service-to-service lookups: a franchise by code (optionally for an application) and the franchise claim of a user. */
class InternalFranchiseControllerTest {

    private final FranchiseUseCase useCase = mock(FranchiseUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalFranchiseController(useCase)).setControllerAdvice(new GlobalExceptionHandler()).build();

    private static FranchiseView franchise() {
        return FranchiseView.of("f1", "RBM-00001", "RBM-00001", "o", "ACTIVE", List.of(new ApplicationView("MATRIMONY", 5, 0, BigDecimal.TEN, "INR")));
    }

    @Test
    void aKnownCodeIsFoundWithItsApplications() throws Exception {
        when(useCase.byCode("org-a", "RBM-00001")).thenReturn(Optional.of(franchise()));

        mvc.perform(get("/api/v1/franchise/internal/by-code/RBM-00001").param("tenantId", "org-a")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.found").value(true)).andExpect(jsonPath("$.responseObject.franchiseId").value("f1"))
                .andExpect(jsonPath("$.responseObject.applications[0]").value("MATRIMONY"));
    }

    @Test
    void theApplicationFilterHidesAFranchiseThatDoesNotOfferIt() throws Exception {
        when(useCase.byCode("org-a", "RBM-00001")).thenReturn(Optional.of(franchise()));

        mvc.perform(get("/api/v1/franchise/internal/by-code/RBM-00001").param("tenantId", "org-a").param("applicationCode", "matrimony"))
                .andExpect(jsonPath("$.responseObject.found").value(true));
        mvc.perform(get("/api/v1/franchise/internal/by-code/RBM-00001").param("tenantId", "org-a").param("applicationCode", "RIDE"))
                .andExpect(jsonPath("$.responseObject.found").value(false)).andExpect(jsonPath("$.responseObject.applications").isEmpty());
        mvc.perform(get("/api/v1/franchise/internal/by-code/RBM-00001").param("tenantId", "org-a").param("applicationCode", " "))
                .andExpect(jsonPath("$.responseObject.found").value(true));
    }

    @Test
    void anUnknownCodeOrAnotherOrganizationIsNotFoundButStill200() throws Exception {
        when(useCase.byCode("org-b", "RBM-00001")).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/franchise/internal/by-code/RBM-00001").param("tenantId", "org-b")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.found").value(false));
        mvc.perform(get("/api/v1/franchise/internal/by-code/RBM-00001")).andExpect(status().isBadRequest());
    }

    @Test
    void theClaimsOfAUserAreTheirFranchiseIds() throws Exception {
        when(useCase.franchiseIdsOf("org-a", "u1")).thenReturn(List.of("f1", "f2"));

        mvc.perform(get("/api/v1/franchise/internal/claims").param("tenantId", "org-a").param("userId", "u1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject[0]").value("f1")).andExpect(jsonPath("$.responseObject[1]").value("f2"));
        mvc.perform(get("/api/v1/franchise/internal/claims").param("tenantId", "org-a")).andExpect(status().isBadRequest());
    }
}
