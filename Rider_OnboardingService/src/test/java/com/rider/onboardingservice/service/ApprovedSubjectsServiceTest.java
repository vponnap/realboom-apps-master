package com.rider.onboardingservice.service;

import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.security.TenantAccessConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApprovedSubjectsServiceTest {

    private OnboardingSubmissionRepository repository;
    private ApprovedSubjectsService service;

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingSubmissionRepository.class);
        service = new ApprovedSubjectsService(repository);
    }

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void callerIs(String role, String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("svc", role, tenantId));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    void asksForTheCallersOrganizationOnlyWithTheTypeUpperCasedAndTheIdsCleanedUp() {
        callerIs(TenantAccessConstants.SERVICE_ROLE, "org-a");
        when(repository.findApprovedSubjectIds("DRIVER", List.of("d1", "d2"), false, "org-a")).thenReturn(Arrays.asList("d1", null));

        assertThat(service.approvedSubjects(" driver ", Arrays.asList(" d1 ", "d2", "d1", "", null))).containsExactly("d1");
    }

    @Test
    void aServiceCallerWithNoOrganizationIsUnrestricted() {
        callerIs(TenantAccessConstants.SERVICE_ROLE, null);
        when(repository.findApprovedSubjectIds("DRIVER", List.of("d1"), true, "")).thenReturn(List.of("d1"));

        assertThat(service.approvedSubjects("DRIVER", List.of("d1"))).containsExactly("d1");
    }

    @Test
    void asksNothingForNoIds() {
        callerIs(TenantAccessConstants.SERVICE_ROLE, "org-a");

        assertThat(service.approvedSubjects("DRIVER", null)).isEmpty();
        assertThat(service.approvedSubjects("DRIVER", List.of(" "))).isEmpty();
        verify(repository, never()).findApprovedSubjectIds(anyString(), anyCollection(), anyBoolean(), anyString());
    }

    @Test
    void refusesAMissingTypeAndTooManyIds() {
        assertThatThrownBy(() -> service.approvedSubjects(" ", List.of("d1"))).isInstanceOf(OnboardingException.class)
                .hasMessage(ApprovedSubjectsConstants.MSG_TYPE_REQUIRED);
        List<String> many = new ArrayList<>(IntStream.rangeClosed(0, ApprovedSubjectsConstants.MAX_SUBJECT_IDS).mapToObj(i -> "d" + i).toList());
        assertThatThrownBy(() -> service.approvedSubjects("DRIVER", many)).isInstanceOf(OnboardingException.class)
                .hasMessage(ApprovedSubjectsConstants.MSG_TOO_MANY);
    }
}
