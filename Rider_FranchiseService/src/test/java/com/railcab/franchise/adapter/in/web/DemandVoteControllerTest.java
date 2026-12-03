package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.DemandVoteUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.demand.DemandIntent;
import com.railcab.franchise.domain.demand.DemandVoteStore.PlaceDemand;

import jakarta.validation.Validation;

/** The demand-vote endpoints: the organization and person from the token, 201 for a new vote and 200 for a repeat, the summary shape. */
class DemandVoteControllerTest {

    private final DemandVoteUseCase useCase = mock(DemandVoteUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new DemandVoteController(useCase, mapper)).setControllerAdvice(new GlobalExceptionHandler()).build();
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("u1", "n/a", List.of());
        auth.setDetails(new CallerDetails("org-a", false));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static String body(String intent) {
        return "{\"requestObject\":{\"applicationCode\":\"RIDE\",\"locationId\":\"loc-1\",\"intent\":\"" + intent + "\"}}";
    }

    @Test
    void aNewVoteIs201AndTakesOrganizationAndPersonFromTheToken() throws Exception {
        when(useCase.vote("org-a", "u1", "RIDE", "loc-1", DemandIntent.PARTNER)).thenReturn(new DemandVoteUseCase.VoteResult(true));

        mvc.perform(post("/api/v1/franchise/demand-votes").contentType(MediaType.APPLICATION_JSON).content(body("partner")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.recorded").value(true));
    }

    @Test
    void aRepeatedVoteIs200() throws Exception {
        when(useCase.vote("org-a", "u1", "RIDE", "loc-1", DemandIntent.CUSTOMER)).thenReturn(new DemandVoteUseCase.VoteResult(false));

        mvc.perform(post("/api/v1/franchise/demand-votes").contentType(MediaType.APPLICATION_JSON).content(body("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.recorded").value(false));
    }

    @Test
    void anUnknownIntentOrMissingFieldIsABadRequestAndNothingIsRecorded() throws Exception {
        mvc.perform(post("/api/v1/franchise/demand-votes").contentType(MediaType.APPLICATION_JSON).content(body("BOSS")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/franchise/demand-votes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"applicationCode\":\"RIDE\",\"intent\":\"CUSTOMER\"}}"))
                .andExpect(status().isBadRequest());
        verify(useCase, never()).vote(any(), any(), any(), any(), any());
    }

    @Test
    void theSummaryShowsCountsAndCoverageButNoVoters() throws Exception {
        when(useCase.summary(eq("org-a"), eq("RIDE"), eq("loc-state"), isNull(), isNull(), any())).thenReturn(new Paging.Result<>(
                List.of(new PlaceDemand("loc-d", "AP-KR", "Krishna", "DISTRICT", 4, 2, 1, 1, "RBM-00001")), 0, 20, 1));

        mvc.perform(get("/api/v1/franchise/demand-votes/summary").param("applicationCode", "RIDE").param("parentId", "loc-state"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].name").value("Krishna"))
                .andExpect(jsonPath("$.responseObject.items[0].total").value(4))
                .andExpect(jsonPath("$.responseObject.items[0].partners").value(1))
                .andExpect(jsonPath("$.responseObject.items[0].covered").value(true))
                .andExpect(jsonPath("$.responseObject.items[0].coveringFranchiseCode").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.items[0].userId").doesNotExist())
                .andExpect(jsonPath("$.responseObject.totalElements").value(1));
    }

    @Test
    void theSummaryNeedsTheApplication() throws Exception {
        mvc.perform(get("/api/v1/franchise/demand-votes/summary")).andExpect(status().isBadRequest());
    }

    @Test
    void thePlaceForThePromptIsLookedUpInTheCallersOrganization() throws Exception {
        when(useCase.place("org-a", "RIDE", 16.5, 80.6, null, null))
                .thenReturn(new com.railcab.franchise.domain.demand.DemandPlace(true, "loc-1", "NZ", "Nuzvid", "TOWN", null));
        when(useCase.place("org-a", "MATRI", null, null, "Nuzvid", "Andhra Pradesh"))
                .thenReturn(new com.railcab.franchise.domain.demand.DemandPlace(true, "loc-1", "NZ", "Nuzvid", "TOWN", "RBM-00001"));

        mvc.perform(get("/api/v1/franchise/demand-votes/place").param("applicationCode", "RIDE").param("lat", "16.5").param("lng", "80.6")
                        .param("tenantId", "org-b"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.found").value(true))
                .andExpect(jsonPath("$.responseObject.locationId").value("loc-1"))
                .andExpect(jsonPath("$.responseObject.covered").value(false));
        mvc.perform(get("/api/v1/franchise/demand-votes/place").param("applicationCode", "MATRI").param("city", "Nuzvid")
                        .param("state", "Andhra Pradesh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.covered").value(true))
                .andExpect(jsonPath("$.responseObject.coveringFranchiseCode").value("RBM-00001"));
    }

    @Test
    void aPlaceQueryWithoutPointOrCityIsA400() throws Exception {
        when(useCase.place("org-a", "RIDE", null, null, null, null))
                .thenThrow(com.railcab.franchise.domain.FranchiseException.invalid("Give a point (lat and lng) or a city"));

        mvc.perform(get("/api/v1/franchise/demand-votes/place").param("applicationCode", "RIDE")).andExpect(status().isBadRequest());
    }
}
