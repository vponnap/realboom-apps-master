package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.SetupChecklistUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.setup.SetupChecklist;
import com.railcab.franchise.domain.setup.SetupChecklist.ApplicationSetup;
import com.railcab.resilient.DownstreamUnavailableException;

/** The checklist endpoint: always the caller's own organization (from the token), and a UAM outage is a 503, not an empty list. */
class SetupChecklistControllerTest {
    private static final String PATH = "/api/v1/franchise/setup-checklist";

    private final SetupChecklistUseCase checklists = mock(SetupChecklistUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken("staff-1", null, List.of());
        auth.setDetails(new CallerDetails("org-a", false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        mvc = MockMvcBuilders.standaloneSetup(new SetupChecklistController(checklists)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void answersTheCallersOwnOrganization() throws Exception {
        when(checklists.checklist("org-a")).thenReturn(new SetupChecklist("FRANCHISE", true, true,
                List.of(new ApplicationSetup("RIDE", true, false, true))));

        mvc.perform(get(PATH).param("tenantId", "org-b")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.operatingModel").value("FRANCHISE"))
                .andExpect(jsonPath("$.responseObject.complete").value(false))
                .andExpect(jsonPath("$.responseObject.applications[0].applicationCode").value("RIDE"))
                .andExpect(jsonPath("$.responseObject.applications[0].packageTemplate").value(false))
                .andExpect(jsonPath("$.responseObject.applications[0].complete").value(false));
        verify(checklists).checklist("org-a");
    }

    @Test
    void aUamOutageIsA503() throws Exception {
        when(checklists.checklist(anyString())).thenThrow(new DownstreamUnavailableException("uam", DownstreamUnavailableException.Reason.FAILED, null));

        mvc.perform(get(PATH)).andExpect(status().isServiceUnavailable());
    }
}
