package com.rider.onboardingservice.integration.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.readiness.adapter.out.WorkflowReviewProcessLookup;
import com.rider.onboardingservice.readiness.application.OnboardingReadinessService;
import com.rider.onboardingservice.readiness.application.ReviewProcessLookupException;
import com.rider.onboardingservice.readiness.domain.ReadinessCheck;
import com.rider.onboardingservice.readiness.domain.ReadinessStatus;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The process lookup of Rider_WorkflowService: the call, its answers, and an outage that must never read as PASS. */
class WorkflowProcessExistsTest {

    private final List<ClientRequest> sent = new ArrayList<>();

    private WorkflowServiceClient client(Function<ClientRequest, Mono<ClientResponse>> answer) {
        WebClient webClient = WebClient.builder()
                .baseUrl("http://workflow.test/api/v1")
                .defaultHeader("Authorization", "Bearer service-token")
                .exchangeFunction(request -> {
                    sent.add(request);
                    return answer.apply(request);
                })
                .build();
        return new WorkflowServiceClient(webClient, new ObjectMapper());
    }

    private static Mono<ClientResponse> json(HttpStatus status, String body) {
        return Mono.just(ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .body(body).build());
    }

    @Test
    void askingForAnExistingProcessSendsAGetWithKeyAndOrganizationAndReadsTrue() {
        WorkflowServiceClient client = client(r -> json(HttpStatus.OK,
                "{\"status\":true,\"object\":{\"processKey\":\"generic-review\",\"exists\":true}}"));

        assertTrue(client.processExists("generic-review", "org-a"));

        assertEquals(1, sent.size());
        ClientRequest request = sent.get(0);
        assertEquals("GET", request.method().name());
        assertEquals("/api/v1/workflow/internal/process-definitions/exists", request.url().getPath());
        assertEquals("processKey=generic-review&tenantId=org-a", request.url().getQuery());
        assertEquals("Bearer service-token", request.headers().getFirst("Authorization"));
    }

    @Test
    void aMissingProcessIsFalse() {
        WorkflowServiceClient client = client(r -> json(HttpStatus.OK,
                "{\"status\":true,\"object\":{\"processKey\":\"nope\",\"exists\":false}}"));

        assertFalse(client.processExists("nope", "org-a"));
    }

    @Test
    void anAnswerWithoutExistsIsAnErrorNotFalse() {
        WorkflowServiceClient client = client(r -> json(HttpStatus.OK, "{\"status\":true,\"object\":{}}"));

        assertThrows(WorkflowIntegrationException.class, () -> client.processExists("k", "o"));
    }

    @Test
    void aRejectionIsAnErrorAndIsNotRetried() {
        WorkflowServiceClient client = client(r -> json(HttpStatus.FORBIDDEN, "{\"errorMsg\":\"services only\"}"));

        WorkflowIntegrationException e = assertThrows(WorkflowIntegrationException.class, () -> client.processExists("k", "o"));

        assertTrue(e.getMessage().contains("services only"));
        assertEquals(1, sent.size());
    }

    @Test
    void aServerErrorIsRetriedAtMostByThePolicyThenSurfacesAsAnError() {
        WorkflowServiceClient client = client(r -> json(HttpStatus.SERVICE_UNAVAILABLE, "{}"));

        assertThrows(WorkflowIntegrationException.class, () -> client.processExists("k", "o"));

        assertTrue(sent.size() >= 1 && sent.size() <= 2, "attempts: " + sent.size());
    }

    @Test
    void anUnreachableServiceIsAnError() {
        WorkflowServiceClient client = client(r -> Mono.error(new java.io.IOException("connection refused")));

        assertThrows(WorkflowIntegrationException.class, () -> client.processExists("k", "o"));
    }

    @Test
    void anOutageGivesAnUnknownReadinessCheckNeverPass() {
        OnboardingReadinessService readiness = readinessOver(client(r -> Mono.error(new java.io.IOException("down"))));

        ReadinessCheck review = review(readiness);

        assertEquals(ReadinessStatus.UNKNOWN, review.status());
        assertEquals("WORKFLOW_UNAVAILABLE", review.params().get("reason"));
    }

    @Test
    void aWorkflowThatAnswersFalseGivesAFailingReadinessCheck() {
        OnboardingReadinessService readiness = readinessOver(client(r -> json(HttpStatus.OK,
                "{\"status\":true,\"object\":{\"processKey\":\"generic-review\",\"exists\":false}}")));

        ReadinessCheck review = review(readiness);

        assertEquals(ReadinessStatus.FAIL, review.status());
        assertEquals("generic-review", review.params().get("missingKeys"));
    }

    @Test
    void theAdapterReportsATimeoutCauseAsATimeout() {
        WorkflowServiceClient failing = mock(WorkflowServiceClient.class);
        when(failing.processExists(anyString(), anyString())).thenThrow(
                new WorkflowIntegrationException("slow", new RuntimeException(new TimeoutException("12s"))));

        ReviewProcessLookupException e = assertThrows(ReviewProcessLookupException.class,
                () -> new WorkflowReviewProcessLookup(failing).exists("k", "o"));

        assertTrue(e.isTimeout());
    }

    @Test
    void theAdapterReportsAnyOtherFailureAsNotATimeoutAndPassesAnswersThrough() {
        WorkflowServiceClient failing = mock(WorkflowServiceClient.class);
        when(failing.processExists("bad", "o")).thenThrow(new WorkflowIntegrationException("boom"));
        when(failing.processExists("good", "o")).thenReturn(true);
        WorkflowReviewProcessLookup lookup = new WorkflowReviewProcessLookup(failing);

        assertFalse(assertThrows(ReviewProcessLookupException.class, () -> lookup.exists("bad", "o")).isTimeout());
        assertTrue(lookup.exists("good", "o"));
    }

    private static OnboardingReadinessService readinessOver(WorkflowServiceClient client) {
        OnboardingTypeRepository types = mock(OnboardingTypeRepository.class);
        OnboardingSchemaRepository schemas = mock(OnboardingSchemaRepository.class);
        OnboardingTypeEntity customer = new OnboardingTypeEntity();
        customer.setCode("CUSTOMER");
        customer.setActive(true);
        customer.setRequiresReview(true);
        when(types.findAll()).thenReturn(List.of(customer));
        when(schemas.findByTypeCodeAndStatus(anyString(), any())).thenReturn(Optional.empty());
        return new OnboardingReadinessService(types, schemas, new WorkflowReviewProcessLookup(client), Clock.systemUTC(),
                Duration.ofSeconds(30));
    }

    private static ReadinessCheck review(OnboardingReadinessService readiness) {
        return readiness.evaluate("BESTRIDE_RIDER_APP", "org-a").checks().stream()
                .filter(c -> "ONBOARDING_REVIEW_PROCESS_AVAILABLE".equals(c.id())).findFirst().orElseThrow();
    }
}
