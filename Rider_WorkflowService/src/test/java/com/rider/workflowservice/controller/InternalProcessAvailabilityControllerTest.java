package com.rider.workflowservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.exception.GlobalExceptionHandler;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.GatewayElevation;
import com.rider.workflowservice.security.JwtAuthFilter;
import com.rider.workflowservice.security.JwtProperties;
import com.rider.workflowservice.security.JwtService;
import com.rider.workflowservice.service.ProcessAvailabilityService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP contract of GET /api/v1/workflow/internal/process-definitions/exists: service identity only. */
class InternalProcessAvailabilityControllerTest {

    private static final String PATH = "/api/v1/workflow/internal/process-definitions/exists";
    private static final String SECRET = "a-test-secret-that-is-long-enough-for-hs256-signing-keys-1234567890";

    private ProcessAvailabilityService availability;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        availability = Mockito.mock(ProcessAvailabilityService.class);
        JwtAuthFilter filter = new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 1)), new ObjectMapper(),
                new GatewayElevation("forward-key"));
        mvc = MockMvcBuilders.standaloneSetup(new InternalProcessAvailabilityController(availability))
                .setControllerAdvice(new GlobalExceptionHandler()).addFilters(filter).build();
    }

    private static String token(String role) {
        return "Bearer " + Jwts.builder().subject("rider-onboarding-service").claim("role", role)
                .claim("roles", List.of(role)).expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private static MockHttpServletRequestBuilder request(String query) {
        return get(PATH + query).servletPath(PATH);
    }

    @Test
    void aServiceGetsTrueForAnExistingProcess() throws Exception {
        when(availability.isAvailable("generic-review", "org-a")).thenReturn(true);

        mvc.perform(request("?processKey=generic-review&tenantId=org-a").header("Authorization", token("SERVICE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object.processKey").value("generic-review"))
                .andExpect(jsonPath("$.object.exists").value(true));
    }

    @Test
    void aMissingProcessIsFalseNotAnError() throws Exception {
        when(availability.isAvailable("nope", "org-a")).thenReturn(false);

        mvc.perform(request("?processKey=nope&tenantId=org-a").header("Authorization", token("SERVICE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.exists").value(false));
    }

    @Test
    void theOrganizationIsPassedOnSoAnotherOrganizationsDefinitionIsNotReported() throws Exception {
        when(availability.isAvailable("custom", "org-a")).thenReturn(true);
        when(availability.isAvailable("custom", "org-b")).thenReturn(false);

        mvc.perform(request("?processKey=custom&tenantId=org-b").header("Authorization", token("SERVICE")))
                .andExpect(jsonPath("$.object.exists").value(false));
    }

    @Test
    void noCredentialIs401() throws Exception {
        mvc.perform(request("?processKey=k&tenantId=o")).andExpect(status().isUnauthorized());
        verifyNoInteractions(availability);
    }

    @Test
    void aStaffMemberIs403() throws Exception {
        mvc.perform(request("?processKey=k&tenantId=o").header("Authorization", token("ADMIN")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(availability);
    }

    @Test
    void blankParametersAre400() throws Exception {
        when(availability.isAvailable(" ", "org-a"))
                .thenThrow(new WorkflowException("processKey and tenantId are required."));

        mvc.perform(request("").param("processKey", " ").param("tenantId", "org-a").header("Authorization", token("SERVICE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false));
    }
}
