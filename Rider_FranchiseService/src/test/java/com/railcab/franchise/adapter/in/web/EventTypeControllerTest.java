package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.railcab.franchise.application.EventTypeUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.eventtype.EventType;

import jakarta.validation.Validation;

/** The event type admin API: the organization comes from the token, the envelope is unwrapped, conflicts and stale versions are 409. */
class EventTypeControllerTest {

    private static final String PATH = "/api/v1/franchise/event-types";

    private final EventTypeUseCase eventTypes = mock(EventTypeUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken("admin-1", null, List.of());
        auth.setDetails(new CallerDetails("org-a", false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new EventTypeController(eventTypes, mapper)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static EventTypeUseCase.View ride(boolean shared, boolean active) {
        return new EventTypeUseCase.View(new EventType("id-1", shared ? null : "org-a", "RIDE_COMPLETED", "BESTRIDE_RIDER_APP",
                "A finished ride", true, active, 1), shared);
    }

    @Test
    void listsTheCatalogOfTheSessionsOrganization() throws Exception {
        when(eventTypes.list("org-a", "BESTRIDE_RIDER_APP", true)).thenReturn(List.of(ride(true, true)));

        mvc.perform(get(PATH).param("applicationCode", "BESTRIDE_RIDER_APP").param("activeOnly", "true")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject[0].code").value("RIDE_COMPLETED"))
                .andExpect(jsonPath("$.responseObject[0].shared").value(true))
                .andExpect(jsonPath("$.responseObject[0].locationBased").value(true))
                .andExpect(jsonPath("$.responseObject[0].version").value(1));
    }

    @Test
    void addsAnEventTypeFromTheEnvelope() throws Exception {
        when(eventTypes.create(eq("org-a"), eq("admin-1"), any())).thenReturn(ride(false, true));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"code\":\"RIDE_COMPLETED\",\"applicationCode\":\"BESTRIDE_RIDER_APP\",\"locationBased\":true}}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.responseObject.shared").value(false));

        ArgumentCaptor<EventTypeUseCase.Command> command = ArgumentCaptor.forClass(EventTypeUseCase.Command.class);
        verify(eventTypes).create(eq("org-a"), eq("admin-1"), command.capture());
        assertThat(command.getValue().locationBased()).isTrue();
        assertThat(command.getValue().active()).isNull();
    }

    @Test
    void changesAnEventTypeAndAStaleVersionIsA409() throws Exception {
        when(eventTypes.update(eq("org-a"), eq("admin-1"), eq("RIDE_COMPLETED"), any())).thenReturn(ride(false, false))
                .thenThrow(FranchiseException.conflict("stale"));
        String body = "{\"requestObject\":{\"active\":false,\"version\":1}}";

        mvc.perform(put(PATH + "/RIDE_COMPLETED").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.active").value(false));
        mvc.perform(put(PATH + "/RIDE_COMPLETED").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
    }

    @Test
    void anOverlongDescriptionIsRefusedBeforeTheUseCase() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"code\":\"X\",\"applicationCode\":\"A\",\"description\":\"" + "d".repeat(301) + "\"}}"))
                .andExpect(status().isBadRequest());
        verify(eventTypes, never()).create(any(), any(), any());
    }

    @Test
    void withoutAnOrganizationInTheTokenNothingIsListed() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(get(PATH)).andExpect(status().isBadRequest());
    }
}
