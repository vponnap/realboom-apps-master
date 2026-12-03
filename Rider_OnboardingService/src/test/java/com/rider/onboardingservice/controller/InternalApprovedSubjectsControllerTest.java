package com.rider.onboardingservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.exception.GlobalExceptionHandler;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.security.JwtAuthFilter;
import com.rider.onboardingservice.security.JwtProperties;
import com.rider.onboardingservice.security.JwtService;
import com.rider.onboardingservice.security.TenantAccessConstants;
import com.rider.onboardingservice.service.ApprovedSubjectsConstants;
import com.rider.onboardingservice.service.ApprovedSubjectsService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP contract of GET /api/v1/internal/submissions/approved-subjects, and that only the backend service identity reaches it. */
class InternalApprovedSubjectsControllerTest {

    private static final String PATH = ApprovedSubjectsConstants.APPROVED_SUBJECTS_PATH;
    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";

    private ApprovedSubjectsService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ApprovedSubjectsService.class);
        mvc = MockMvcBuilders.standaloneSetup(new InternalApprovedSubjectsController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void answersTheApprovedIdsInTheEnvelope() throws Exception {
        when(service.approvedSubjects(eq("DRIVER"), any())).thenReturn(new LinkedHashSet<>(List.of("d1", "d3")));

        mvc.perform(get(PATH).param("typeCode", "DRIVER").param("subjectIds", "d1,d2,d3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data[0]").value("d1"))
                .andExpect(jsonPath("$.data[1]").value("d3"));
        verify(service).approvedSubjects("DRIVER", List.of("d1", "d2", "d3"));
    }

    @Test
    void aMissingTypeOrTooManyIdsIs400() throws Exception {
        when(service.approvedSubjects(isNull(), any())).thenThrow(new OnboardingException(ApprovedSubjectsConstants.MSG_TYPE_REQUIRED));
        mvc.perform(get(PATH).param("subjectIds", "d1")).andExpect(status().isBadRequest());
        doThrow(new OnboardingException(ApprovedSubjectsConstants.MSG_TOO_MANY)).when(service).approvedSubjects(eq("DRIVER"), any());
        mvc.perform(get(PATH).param("typeCode", "DRIVER").param("subjectIds", "d1")).andExpect(status().isBadRequest());
    }

    // ---- protection: the path is under the internal prefix guarded by JwtAuthFilter ----

    private static String token(String role) {
        return Jwts.builder().subject("rider-admin").claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private static MockHttpServletResponse filter(String authorization, MockFilterChain chain) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", PATH);
        request.setServletPath(PATH);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        request.addHeader(TenantAccessConstants.TENANT_HEADER, "org-a");
        MockHttpServletResponse response = new MockHttpServletResponse();
        new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 5)), new ObjectMapper().findAndRegisterModules()).doFilter(request, response, chain);
        return response;
    }

    @Test
    void onlyTheServiceIdentityGetsThrough() throws Exception {
        MockFilterChain anonymous = new MockFilterChain();
        assertEquals(401, filter(null, anonymous).getStatus());
        assertNull(anonymous.getRequest());

        MockFilterChain admin = new MockFilterChain();
        assertEquals(401, filter("Bearer " + token("SUPER_ADMIN"), admin).getStatus());
        assertNull(admin.getRequest());

        MockFilterChain serviceCall = new MockFilterChain();
        assertEquals(200, filter("Bearer " + token("SERVICE"), serviceCall).getStatus());
    }
}
