package com.rider.admin.integration.onboarding;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Rider_OnboardingService's internal API. Onboarding owns the submissions; AdminAPI only asks which accounts finished
 * onboarding (every review step approved), never keeps a copy. A read: retried under the onboarding profile, and an outage
 * surfaces as the 503 {@link InternalApiErrors} throws, so the caller chooses an explicit degraded answer.
 */
@Component
public class OnboardingServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    public OnboardingServiceClient(@Qualifier("onboardingServiceWebClient") WebClient webClient, ResilientCallers callers) {
        this.webClient = webClient;
        this.caller = callers.get(DownstreamDefaults.ONBOARDING);
    }

    /** The ids among {@code subjectIds} with an approved submission of {@code typeCode}, in the caller's organization. */
    public Set<String> approvedSubjects(String typeCode, Collection<String> subjectIds) {
        Set<String> out = new LinkedHashSet<>();
        for (List<String> batch : batches(subjectIds)) {
            JsonNode body = InternalApiErrors.get(IntegrationConstants.ONBOARDING_SERVICE, caller, () -> webClient.get()
                    .uri(b -> b.path(IntegrationConstants.ONBOARDING_APPROVED_SUBJECTS_PATH)
                            .queryParam("typeCode", typeCode)
                            .queryParam("subjectIds", String.join(",", batch)).build())
                    .retrieve().bodyToMono(JsonNode.class));
            if (body != null) {
                body.path(IntegrationConstants.ONBOARDING_DATA).forEach(id -> out.add(id.asText()));
            }
        }
        return out;
    }

    private static List<List<String>> batches(Collection<String> values) {
        if (values == null) {
            return List.of();
        }
        List<String> distinct = values.stream().filter(v -> v != null && !v.isBlank()).distinct().toList();
        List<List<String>> out = new ArrayList<>();
        for (int i = 0; i < distinct.size(); i += IntegrationConstants.ONBOARDING_MAX_BATCH) {
            out.add(distinct.subList(i, Math.min(i + IntegrationConstants.ONBOARDING_MAX_BATCH, distinct.size())));
        }
        return out;
    }
}
