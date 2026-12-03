package com.railcab.franchise.adapter.in.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.SaleOperatorUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.PlaceCoverage.CoveringFranchise;

/** The service-to-service lookup of the franchise operating a sale in a place. */
class InternalOperatorControllerTest {

    private final SaleOperatorUseCase useCase = mock(SaleOperatorUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalOperatorController(useCase))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void aCoveredPlaceAnswersTheFranchiseAndThePlaceItHolds() throws Exception {
        when(useCase.operatorOf("org-a", "RIDE", "town-1", null, null)).thenReturn(Optional.of(new CoveringFranchise("f1", "RBM-00001", "district-1")));

        mvc.perform(get("/api/v1/franchise/internal/operator").param("tenantId", "org-a").param("applicationCode", "RIDE").param("locationId", "town-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.covered").value(true))
                .andExpect(jsonPath("$.responseObject.franchiseId").value("f1"))
                .andExpect(jsonPath("$.responseObject.code").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.heldLocationId").value("district-1"));
    }

    @Test
    void thePickupPointIsPassedOnWithOrWithoutTheCity() throws Exception {
        when(useCase.operatorOf("org-a", "RIDE", "city-1", 16.51, 80.63)).thenReturn(Optional.of(new CoveringFranchise("f-w", "RBM-00007", "ward-12")));
        when(useCase.operatorOf("org-a", "RIDE", null, 16.51, 80.63)).thenReturn(Optional.of(new CoveringFranchise("f-w", "RBM-00007", "ward-12")));

        mvc.perform(get("/api/v1/franchise/internal/operator").param("tenantId", "org-a").param("applicationCode", "RIDE")
                        .param("locationId", "city-1").param("lat", "16.51").param("lng", "80.63"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.heldLocationId").value("ward-12"));
        mvc.perform(get("/api/v1/franchise/internal/operator").param("tenantId", "org-a").param("applicationCode", "RIDE")
                        .param("lat", "16.51").param("lng", "80.63"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.franchiseId").value("f-w"));
    }

    @Test
    void anUncoveredPlaceIsStill200ButNotCovered() throws Exception {
        when(useCase.operatorOf("org-a", "RIDE", "town-2", null, null)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/franchise/internal/operator").param("tenantId", "org-a").param("applicationCode", "RIDE").param("locationId", "town-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.covered").value(false))
                .andExpect(jsonPath("$.responseObject.franchiseId").doesNotExist());
    }

    @Test
    void aMissingOrBlankParameterIsABadRequest() throws Exception {
        when(useCase.operatorOf("org-a", "RIDE", " ", null, null)).thenThrow(FranchiseException.invalid("Place is required"));
        when(useCase.operatorOf("org-a", "RIDE", null, null, null)).thenThrow(FranchiseException.invalid("Place is required"));

        mvc.perform(get("/api/v1/franchise/internal/operator").param("tenantId", "org-a").param("applicationCode", "RIDE"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/franchise/internal/operator").param("tenantId", "org-a").param("applicationCode", "RIDE").param("locationId", " "))
                .andExpect(status().isBadRequest());
    }
}
