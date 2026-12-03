package com.rider.onboardingservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.RecordSubmissionRequest;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.GlobalExceptionHandler;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.security.JwtAuthFilter;
import com.rider.onboardingservice.security.JwtProperties;
import com.rider.onboardingservice.security.JwtService;
import com.rider.onboardingservice.security.TenantAccessConstants;
import com.rider.onboardingservice.service.RecordedSubmission;
import com.rider.onboardingservice.service.SubmissionRecordConstants;
import com.rider.onboardingservice.service.SubmissionRecordService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP contract of POST /api/v1/internal/submissions/record, and that only the backend service identity reaches it. */
class InternalSubmissionRecordControllerTest {

    private static final String PATH = SubmissionRecordConstants.RECORD_PATH;
    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;
    private static final String BODY = "{\"typeCode\":\"MATRIMONY_AGENT_MEMBER\",\"subjectId\":\"user-1\","
            + "\"answers\":{\"email\":\"a@example.com\"},\"source\":\"AGENT\"}";
    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";

    private SubmissionRecordService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(SubmissionRecordService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new InternalSubmissionRecordController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    private static RecordedSubmission recorded(boolean created) {
        return new RecordedSubmission(SubmissionResponse.builder().id("s1").reference("MAT-2026-000007")
                .status(SubmissionStatus.APPROVED).build(), created);
    }

    @Test
    void aNewRecordIs201WithTheSubmission() throws Exception {
        when(service.record(any())).thenReturn(recorded(true));

        mvc.perform(post(PATH).contentType(JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.id").value("s1"))
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        ArgumentCaptor<RecordSubmissionRequest> request = ArgumentCaptor.forClass(RecordSubmissionRequest.class);
        verify(service).record(request.capture());
        assertEquals("MATRIMONY_AGENT_MEMBER", request.getValue().typeCode());
        assertEquals("user-1", request.getValue().subjectId());
        assertEquals(Map.of("email", "a@example.com"), request.getValue().answers());
        assertEquals("AGENT", request.getValue().source());
    }

    @Test
    void anUpdatedRecordIs200() throws Exception {
        when(service.record(any())).thenReturn(recorded(false));

        mvc.perform(post(PATH).contentType(JSON).content(BODY)).andExpect(status().isOk());
    }

    @Test
    void anInvalidBodyIs400AndNeverReachesTheService() throws Exception {
        mvc.perform(post(PATH).contentType(JSON).content("{\"typeCode\":\"\",\"answers\":{}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).contentType(JSON).content("{\"typeCode\":\"T\",\"subjectId\":\"u\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).contentType(JSON)
                        .content("{\"typeCode\":\"T\",\"subjectId\":\"u\",\"answers\":{},\"source\":\"not a code\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void serviceErrorsMapToStatusCodes() throws Exception {
        doThrow(new NotFoundException("unknown")).when(service).record(any());
        mvc.perform(post(PATH).contentType(JSON).content(BODY)).andExpect(status().isNotFound());

        doThrow(new OnboardingException("inactive")).when(service).record(any());
        mvc.perform(post(PATH).contentType(JSON).content(BODY)).andExpect(status().isBadRequest());

        doThrow(new ConflictException("in review")).when(service).record(any());
        mvc.perform(post(PATH).contentType(JSON).content(BODY)).andExpect(status().isConflict());
    }

    // ---- protection: the path is under the internal prefix guarded by JwtAuthFilter ----

    private static String token(String role) {
        return Jwts.builder().subject("matrimonial-api").claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private static MockHttpServletResponse filter(String authorization, String tenant, MockFilterChain chain) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", PATH);
        request.setServletPath(PATH);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        if (tenant != null) {
            request.addHeader(TenantAccessConstants.TENANT_HEADER, tenant);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 5)), new ObjectMapper().findAndRegisterModules()).doFilter(request, response, chain);
        return response;
    }

    @Test
    void onlyTheServiceIdentityGetsThroughAndItsOrganizationHeaderIsUsed() throws Exception {
        MockFilterChain anonymous = new MockFilterChain();
        assertEquals(401, filter(null, null, anonymous).getStatus());
        assertNull(anonymous.getRequest());

        MockFilterChain customer = new MockFilterChain();
        assertEquals(401, filter("Bearer " + token("CUSTOMER"), "org-a", customer).getStatus());
        assertNull(customer.getRequest());

        MockFilterChain serviceCall = new MockFilterChain();
        assertEquals(200, filter("Bearer " + token("SERVICE"), "org-a", serviceCall).getStatus());
        AuthPrincipal principal = (AuthPrincipal) serviceCall.getRequest()
                .getAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE);
        assertEquals("org-a", principal.tenantId());
        assertEquals("SERVICE", principal.role());
    }
}
