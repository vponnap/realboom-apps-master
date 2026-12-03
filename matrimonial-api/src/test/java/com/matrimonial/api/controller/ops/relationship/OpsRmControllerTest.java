package com.matrimonial.api.controller.ops.relationship;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.dto.AddRmNoteRequest;
import com.matrimonial.api.dto.AssignRmRequest;
import com.matrimonial.api.dto.RmAssignmentResponse;
import com.matrimonial.api.dto.RmNoteResponse;
import com.matrimonial.api.exception.InvalidRmAssignmentException;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.ops.RmCaseService;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OpsRmController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class,
        RateLimiterService.class, CorsProperties.class})
class OpsRmControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private RmCaseService rmCaseService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void assignRequiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/v1/matrimony/ops/profiles/profile-1/rm-assignment"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void assignReturnsAssignment() throws Exception {
        when(rmCaseService.assign(eq("ops-1"), eq("profile-1"), any(AssignRmRequest.class))).thenReturn(
                RmAssignmentResponse.builder().profileId("profile-1").opsUserId("ops-1").build());

        mockMvc.perform(put("/api/v1/matrimony/ops/profiles/profile-1/rm-assignment"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.opsUserId").value("ops-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void assignReturnsBadRequestForNonOpsTarget() throws Exception {
        AssignRmRequest request = new AssignRmRequest();
        request.setOpsUserId("user-x");

        when(rmCaseService.assign(eq("ops-1"), eq("profile-1"), any(AssignRmRequest.class)))
                .thenThrow(new InvalidRmAssignmentException("User user-x is not an OPS-role account"));

        mockMvc.perform(put("/api/v1/matrimony/ops/profiles/profile-1/rm-assignment")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_RM_ASSIGNMENT"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void listMineReturnsResults() throws Exception {
        when(rmCaseService.listMine(eq("ops-1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                RmAssignmentResponse.builder().profileId("profile-1").opsUserId("ops-1").build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/rm-assignments/mine"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].profileId").value("profile-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void addNoteReturnsCreated() throws Exception {
        AddRmNoteRequest request = new AddRmNoteRequest();
        request.setNote("Called, will follow up");

        when(rmCaseService.addNote(eq("ops-1"), eq("profile-1"), any(AddRmNoteRequest.class))).thenReturn(
                RmNoteResponse.builder().id("note-1").profileId("profile-1").note("Called, will follow up").build());

        mockMvc.perform(post("/api/v1/matrimony/ops/profiles/profile-1/rm-notes")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("note-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void listNotesReturnsResults() throws Exception {
        when(rmCaseService.listNotes(eq("profile-1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                RmNoteResponse.builder().id("note-1").profileId("profile-1").note("first").build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/profiles/profile-1/rm-notes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("note-1"));
    }
}
