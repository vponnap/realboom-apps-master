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

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.CustomerAttributionUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.attribution.AttributionSource;
import com.railcab.franchise.domain.attribution.CustomerAttribution;

/** The internal attribution API: the organization comes from the required header, never the body; a repeat says it changed nothing. */
class InternalAttributionControllerTest {

    private static final String PATH = "/api/v1/franchise/internal/attributions";
    private static final Instant AT = Instant.parse("2026-11-01T10:00:00Z");
    private static final String BODY = """
            {"applicationCode":"PASUPU_KUMKUMA_MATRIMONY_APP","customerUserId":"cust-1","franchiseId":"f1","agentUserId":"agent-1",
             "source":"AGENT_CREATED","tenantId":"org-evil"}""";

    private final CustomerAttributionUseCase attributions = mock(CustomerAttributionUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalAttributionController(attributions))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    private static CustomerAttribution stored() {
        return new CustomerAttribution("org-a", "PASUPU_KUMKUMA_MATRIMONY_APP", "cust-1", "f1", "agent-1", null,
                AttributionSource.AGENT_CREATED, AT, AT);
    }

    @Test
    void recordsForTheOrganizationOfTheHeaderAndIgnoresAnyInTheBody() throws Exception {
        when(attributions.record(eq("org-a"), any())).thenReturn(new CustomerAttributionUseCase.Recorded(stored(), true));

        mvc.perform(put(PATH).header("X-Tenant-Id", "org-a").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.agentUserId").value("agent-1"))
                .andExpect(jsonPath("$.responseObject.changed").value(true))
                .andExpect(jsonPath("$.responseObject.source").value("AGENT_CREATED"));

        ArgumentCaptor<CustomerAttributionUseCase.Command> command = ArgumentCaptor.forClass(CustomerAttributionUseCase.Command.class);
        verify(attributions).record(eq("org-a"), command.capture());
        assertThat(command.getValue().source()).isEqualTo(AttributionSource.AGENT_CREATED);
        assertThat(command.getValue().franchiseId()).isEqualTo("f1");
    }

    @Test
    void withoutTheOrganizationHeaderNothingIsRecorded() throws Exception {
        mvc.perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isBadRequest());
        mvc.perform(put(PATH).header("X-Tenant-Id", " ").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isBadRequest());
        mvc.perform(get(PATH).param("application", "X").param("customer", "c")).andExpect(status().isBadRequest());
        verify(attributions, never()).record(any(), any());
    }

    @Test
    void anIncompleteRequestIsRefused() throws Exception {
        mvc.perform(put(PATH).header("X-Tenant-Id", "org-a").contentType(MediaType.APPLICATION_JSON)
                .content("{\"applicationCode\":\"APP\",\"customerUserId\":\"cust-1\",\"agentUserId\":\"a\"}")).andExpect(status().isBadRequest());
        mvc.perform(put(PATH).header("X-Tenant-Id", "org-a").contentType(MediaType.APPLICATION_JSON)
                .content("{\"applicationCode\":\"APP\",\"customerUserId\":\"cust-1\",\"source\":\"GUESSED\"}")).andExpect(status().isBadRequest());
        verify(attributions, never()).record(any(), any());
    }

    @Test
    void readsTheAttributionOfACustomerOr404() throws Exception {
        when(attributions.find("org-a", "PASUPU_KUMKUMA_MATRIMONY_APP", "cust-1")).thenReturn(Optional.of(stored()));
        when(attributions.find("org-b", "PASUPU_KUMKUMA_MATRIMONY_APP", "cust-1")).thenReturn(Optional.empty());

        mvc.perform(get(PATH).header("X-Tenant-Id", "org-a").param("application", "PASUPU_KUMKUMA_MATRIMONY_APP").param("customer", "cust-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.franchiseId").value("f1"));
        mvc.perform(get(PATH).header("X-Tenant-Id", "org-b").param("application", "PASUPU_KUMKUMA_MATRIMONY_APP").param("customer", "cust-1"))
                .andExpect(status().isNotFound());
    }
}
