package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import com.railcab.franchise.application.AgentDealUseCase;
import com.railcab.franchise.application.AgentDealUseCase.DealSheet;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.deal.AgentDeal;
import com.railcab.franchise.domain.deal.AgentDealSettings;
import com.railcab.franchise.domain.deal.PayoutCycle;

import jakarta.validation.Validation;

/** The agent-deal endpoints: the organization and caller come from the token, bodies are validated and mapped, errors use the envelope. */
class AgentDealControllerTest {
    private static final String TENANT = "org-a";
    private static final String USER = "owner-1";
    private static final String URL = "/api/v1/franchise/f1/agents/ag1/deal";

    private final AgentDealUseCase deals = mock(AgentDealUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper().findAndRegisterModules(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new AgentDealController(deals, mapper)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static AgentDeal deal() {
        return new AgentDeal("d1", TENANT, "f1", "MATRIMONY", "ag1", 1, 1500, new BigDecimal("500.00"), BigDecimal.ZERO.setScale(2), PayoutCycle.MONTHLY, "INR",
                LocalDate.of(2026, 11, 1), 7, USER, java.time.Instant.parse("2026-10-31T10:00:00Z"));
    }

    @Test
    void theOwnerSetsTheDealWithTheOrganizationAndCallerFromTheToken() throws Exception {
        when(deals.set(eq(TENANT), eq(USER), any())).thenReturn(new DealSheet("f1", "MATRIMONY", "ag1", deal(), List.of(), List.of(deal())));

        mvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"applicationCode":"MATRIMONY","rateBp":1500,"effectiveFrom":"2026-11-10","minimumPayoutAmount":500,"payoutCycle":"weekly"}}"""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.current.rateBp").value(1500));

        ArgumentCaptor<AgentDealUseCase.SetCommand> command = ArgumentCaptor.forClass(AgentDealUseCase.SetCommand.class);
        verify(deals).set(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().agentUserId()).isEqualTo("ag1");
        assertThat(command.getValue().franchiseId()).isEqualTo("f1");
        assertThat(command.getValue().payoutCycle()).isEqualTo(PayoutCycle.WEEKLY);
        assertThat(command.getValue().effectiveFrom()).isEqualTo(LocalDate.of(2026, 11, 10));
    }

    @Test
    void aBodyWithoutARateOrWithAnUnknownFieldOrCycleIsRefusedBeforeTheUseCase() throws Exception {
        for (String body : List.of("{\"requestObject\":{\"applicationCode\":\"M\"}}",
                "{\"requestObject\":{\"applicationCode\":\"M\",\"rateBp\":1500,\"x\":1}}",
                "{\"requestObject\":{\"applicationCode\":\"M\",\"rateBp\":1500,\"payoutCycle\":\"hourly\"}}",
                "{\"requestObject\":{\"applicationCode\":\"M\",\"rateBp\":1500,\"payoutFeeAmount\":-1}}")) {
            mvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verify(deals, never()).set(any(), any(), any());
    }

    @Test
    void aDomainRefusalIsAnsweredWithItsStatus() throws Exception {
        when(deals.set(any(), any(), any())).thenThrow(FranchiseException.invalid("The agent's rate must be between 10% and 20%"));
        when(deals.read(any(), any(), any(), any(), any())).thenThrow(FranchiseException.notFound("Franchise not found: f1"));

        mvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"applicationCode\":\"M\",\"rateBp\":3000}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("applicationCode", "M")).andExpect(status().isNotFound());
    }

    @Test
    void theOwnerReadsTheDealAndTheAgentReadsTheirOwnWithoutAnyIdInTheRequest() throws Exception {
        when(deals.read(TENANT, USER, "f1", "MATRIMONY", "ag1")).thenReturn(new DealSheet("f1", "MATRIMONY", "ag1", deal(), List.of(), List.of(deal())));
        when(deals.mine(TENANT, USER)).thenReturn(new AgentDealUseCase.MyDeals(List.of(), new AgentDealSettings(1000, 2000, 7, BigDecimal.ZERO,
                BigDecimal.ZERO, PayoutCycle.MONTHLY), List.of()));

        mvc.perform(get(URL).param("applicationCode", "MATRIMONY")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.history.length()").value(1));
        mvc.perform(get("/api/v1/franchise/deals/mine")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.rules.noticeDays").value(7))
                .andExpect(jsonPath("$.responseObject.rules.minRateBp").value(1000));
    }
}
