package com.rider.admin.driver.service;

import com.rider.admin.integration.onboarding.OnboardingServiceClient;
import com.rider.admin.shared.exception.riderException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A driver's BGV is completed once onboarding approved every review step; a cleared one stays, an outage says unknown. */
class DriverBgvResolverTest {

    private OnboardingServiceClient onboarding;
    private DriverBgvResolver resolver;

    @BeforeEach
    void setUp() {
        onboarding = mock(OnboardingServiceClient.class);
        resolver = new DriverBgvResolver(onboarding);
    }

    private static Map<String, Object> row(String id, String dispatchId, String bgv) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", id);
        if (dispatchId != null) row.put("dispatch_driver_id", dispatchId);
        row.put("bgv_status", bgv);
        return row;
    }

    @Test
    void marksTheDriversOnboardingApprovedAsCompletedAndLeavesTheOthersPending() {
        Map<String, Object> approved = row("u1", null, "pending");
        Map<String, Object> notYet = row("u2", null, "pending");
        Map<String, Object> registered = row("admin-7", "u3", "pending");
        when(onboarding.approvedSubjects("DRIVER", List.of("u1", "u2", "u3"))).thenReturn(Set.of("u1", "u3"));

        resolver.apply(List.of(approved, notYet, registered));

        assertThat(approved).containsEntry("bgv_status", "completed");
        assertThat(notYet).containsEntry("bgv_status", "pending");
        assertThat(registered).as("asked by its Dispatch (account) id").containsEntry("bgv_status", "completed");
    }

    @Test
    void neverAsksAboutAClearedBgvARowWithoutAnIdOrAnEmptyList() {
        Map<String, Object> cleared = row("u1", null, "cleared");
        Map<String, Object> noId = row(" ", null, "pending");

        resolver.apply(List.of(cleared, noId));
        resolver.apply(List.of());

        assertThat(cleared).containsEntry("bgv_status", "cleared");
        assertThat(noId).containsEntry("bgv_status", "pending");
        verify(onboarding, never()).approvedSubjects(any(), anyCollection());
    }

    @Test
    void saysUnknownInsteadOfAMaybeWrongPendingWhenOnboardingCannotAnswer() {
        Map<String, Object> pending = row("u1", null, "pending");
        Map<String, Object> cleared = row("u2", null, "cleared");
        when(onboarding.approvedSubjects(any(), anyCollection()))
                .thenThrow(new riderException("OnboardingService is temporarily unavailable", HttpStatus.SERVICE_UNAVAILABLE));

        resolver.apply(List.of(pending, cleared));

        assertThat(pending).containsEntry("bgv_status", "unknown");
        assertThat(cleared).containsEntry("bgv_status", "cleared");
    }
}
