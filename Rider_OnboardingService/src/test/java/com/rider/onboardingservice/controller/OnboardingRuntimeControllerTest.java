package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.CreateSubmissionRequest;
import com.rider.onboardingservice.service.OnboardingDocumentService;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import com.rider.onboardingservice.service.OnboardingSubmissionService;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class OnboardingRuntimeControllerTest {

    @Test
    void aUserIdInTheBodyIsNeverUsedAsTheSubmissionSubject() {
        OnboardingSubmissionService submissions = mock(OnboardingSubmissionService.class);
        OnboardingRuntimeController controller = new OnboardingRuntimeController(
                mock(OnboardingSchemaService.class), submissions, mock(OnboardingDocumentService.class),
                mock(com.rider.onboardingservice.service.SubmissionOrganizationResolver.class));
        CreateSubmissionRequest body = new CreateSubmissionRequest();
        body.setUserId("victim-user-id");

        controller.createSubmission("driver", body);

        verify(submissions).create(org.mockito.ArgumentMatchers.eq("DRIVER"), isNull());
    }

    @Test
    void theChosenOrganizationCodeIsResolvedAndTheResolvedIdIsUsed() {
        OnboardingSubmissionService submissions = mock(OnboardingSubmissionService.class);
        var resolver = mock(com.rider.onboardingservice.service.SubmissionOrganizationResolver.class);
        org.mockito.Mockito.when(resolver.resolveTenantId("MATRIMONY_MEMBER", "ACME")).thenReturn("t-acme");
        OnboardingRuntimeController controller = new OnboardingRuntimeController(
                mock(OnboardingSchemaService.class), submissions, mock(OnboardingDocumentService.class), resolver);
        CreateSubmissionRequest body = new CreateSubmissionRequest();
        body.setOrganizationCode("ACME");

        controller.createSubmission("matrimony_member", body);

        verify(submissions).create("MATRIMONY_MEMBER", null, "t-acme");
    }

    @Test
    void theSignUpRulesSeeTheClientAddressTheProxiesReportAndARefusalCreatesNothing() {
        OnboardingSubmissionService submissions = mock(OnboardingSubmissionService.class);
        var resolver = mock(com.rider.onboardingservice.service.SubmissionOrganizationResolver.class);
        var gate = mock(com.rider.onboardingservice.service.SelfRegistrationGate.class);
        OnboardingRuntimeController controller = new OnboardingRuntimeController(
                mock(OnboardingSchemaService.class), submissions, mock(OnboardingDocumentService.class), resolver);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "selfRegistration", gate);
        org.springframework.mock.web.MockHttpServletRequest forwarded = new org.springframework.mock.web.MockHttpServletRequest();
        forwarded.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.2");
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "httpRequest", forwarded);

        controller.createSubmission("matrimony_member", new CreateSubmissionRequest());

        verify(gate).beforeCreate("MATRIMONY_MEMBER", "203.0.113.9");

        org.springframework.mock.web.MockHttpServletRequest direct = new org.springframework.mock.web.MockHttpServletRequest();
        direct.setRemoteAddr("198.51.100.4");
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "httpRequest", direct);
        controller.createSubmission("matrimony_member", new CreateSubmissionRequest());
        verify(gate).beforeCreate("MATRIMONY_MEMBER", "198.51.100.4");

        org.mockito.Mockito.doThrow(new com.rider.onboardingservice.exception.SelfRegistrationException(
                org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "SIGNUP_RATE_LIMITED", "slow down"))
                .when(gate).beforeCreate(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.clearInvocations(submissions);
        org.junit.jupiter.api.Assertions.assertThrows(com.rider.onboardingservice.exception.SelfRegistrationException.class,
                () -> controller.createSubmission("matrimony_member", new CreateSubmissionRequest()));
        org.mockito.Mockito.verifyNoInteractions(submissions);
    }

    @Test
    void aRefusedOrganizationCreatesNothing() {
        OnboardingSubmissionService submissions = mock(OnboardingSubmissionService.class);
        var resolver = mock(com.rider.onboardingservice.service.SubmissionOrganizationResolver.class);
        org.mockito.Mockito.when(resolver.resolveTenantId(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenThrow(new com.rider.onboardingservice.exception.OnboardingException("no"));
        OnboardingRuntimeController controller = new OnboardingRuntimeController(
                mock(OnboardingSchemaService.class), submissions, mock(OnboardingDocumentService.class), resolver);
        CreateSubmissionRequest body = new CreateSubmissionRequest();
        body.setOrganizationCode("X");

        org.junit.jupiter.api.Assertions.assertThrows(com.rider.onboardingservice.exception.OnboardingException.class,
                () -> controller.createSubmission("matrimony_member", body));
        org.mockito.Mockito.verifyNoInteractions(submissions);
    }

    @Test
    void aRawTenantIdInThePublicBodyIsNeverReadAndAnOutageIs503() throws Exception {
        OnboardingSubmissionService submissions = mock(OnboardingSubmissionService.class);
        var resolver = mock(com.rider.onboardingservice.service.SubmissionOrganizationResolver.class);
        org.mockito.Mockito.when(resolver.resolveTenantId(org.mockito.ArgumentMatchers.anyString(), isNull()))
                .thenThrow(new com.railcab.resilient.DownstreamUnavailableException("uam",
                        com.railcab.resilient.DownstreamUnavailableException.Reason.TIMEOUT, null));
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new OnboardingRuntimeController(
                        mock(OnboardingSchemaService.class), submissions, mock(OnboardingDocumentService.class), resolver))
                .setControllerAdvice(new com.rider.onboardingservice.exception.GlobalExceptionHandler()).build();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/onboarding/MATRIMONY_MEMBER/submissions")
                        .contentType("application/json").content("{\"tenantId\":\"evil\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isServiceUnavailable());
        verify(resolver).resolveTenantId("MATRIMONY_MEMBER", null);
        org.mockito.Mockito.verifyNoInteractions(submissions);
    }
}
