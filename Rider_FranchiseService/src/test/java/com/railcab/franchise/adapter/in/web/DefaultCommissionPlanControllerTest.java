package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.DefaultCommissionPlansUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.rule.RuleScope;

import jakarta.validation.Validation;

/** "Apply default plans": the organization and the actor come from the token, the values are optional, a bad share is a 400. */
class DefaultCommissionPlanControllerTest {

    private static final String PATH = "/api/v1/franchise/commission-plans/defaults";

    private final DefaultCommissionPlansUseCase defaults = mock(DefaultCommissionPlansUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken("admin-1", null, List.of());
        auth.setDetails(new CallerDetails("org-a", false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new DefaultCommissionPlanController(defaults, mapper))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void appliesTheDefaultsOfTheSessionsOrganizationWithTheValuesGiven() throws Exception {
        when(defaults.apply(eq("org-a"), eq("admin-1"), any())).thenReturn(List.of(
                new DefaultCommissionPlansUseCase.Result(RuleScope.ofEventType("DRIVER_SUBSCRIPTION", "BESTRIDE_RIDER_APP"),
                        DefaultCommissionPlansUseCase.Outcome.CREATED, "plan-1"),
                new DefaultCommissionPlansUseCase.Result(RuleScope.ofFranchise("f1", "BESTRIDE_RIDER_APP").withEventType("RIDE_COMPLETED"),
                        DefaultCommissionPlansUseCase.Outcome.EXISTING, null)));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                        {"requestObject":{"effectiveFrom":"2026-12-01","rideProviderBp":9000,"subscriptionOwnerBp":4000}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject[0].outcome").value("CREATED"))
                .andExpect(jsonPath("$.responseObject[0].planId").value("plan-1"))
                .andExpect(jsonPath("$.responseObject[0].scope.eventType").value("DRIVER_SUBSCRIPTION"))
                .andExpect(jsonPath("$.responseObject[1].outcome").value("EXISTING"))
                .andExpect(jsonPath("$.responseObject[1].scope.franchiseId").value("f1"));

        ArgumentCaptor<DefaultCommissionPlansUseCase.Command> command = ArgumentCaptor.forClass(DefaultCommissionPlansUseCase.Command.class);
        verify(defaults).apply(eq("org-a"), eq("admin-1"), command.capture());
        assertThat(command.getValue()).isEqualTo(new DefaultCommissionPlansUseCase.Command(LocalDate.parse("2026-12-01"), 9000, 4000));
    }

    @Test
    void anEmptyRequestUsesTheDefaults() throws Exception {
        when(defaults.apply(any(), any(), any())).thenReturn(List.of());

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());

        verify(defaults).apply("org-a", "admin-1", new DefaultCommissionPlansUseCase.Command(null, null, null));
    }

    @Test
    void aShareAboveOneHundredPercentIsRefused() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                        {"requestObject":{"subscriptionOwnerBp":10001}}""")).andExpect(status().isBadRequest());

        verify(defaults, never()).apply(any(), any(), any());
    }
}
