package com.rider.onboardingservice.integration.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Completing a review acts as the signed-in reviewer when their token is available. */
class WorkflowServiceClientTest {

    private final List<ClientRequest> sent = new ArrayList<>();

    private WorkflowServiceClient client() {
        WebClient webClient = WebClient.builder()
                .baseUrl("http://workflow.test/api/v1")
                .defaultHeader("Authorization", "Bearer service-token")
                .exchangeFunction(request -> {
                    sent.add(request);
                    return Mono.just(ClientResponse.create(org.springframework.http.HttpStatus.OK).build());
                })
                .build();
        return new WorkflowServiceClient(webClient, new ObjectMapper());
    }

    @Test
    void theReviewersOwnTokenIsUsedSoWorkflowAppliesItsRulesToThem() {
        client().completeTask("task-1", "APPROVED", null, "admin-7", "reviewer-token");

        assertEquals("Bearer reviewer-token", sent.get(0).headers().getFirst("Authorization"));
        assertEquals("/api/v1/workflow/tasks/task-1/complete", sent.get(0).url().getPath());
    }

    @Test
    void withoutATokenTheServiceIdentityIsUsed() {
        client().completeTask("task-2", "REJECTED", "Blurry photo", "admin-7", null);

        assertEquals("Bearer service-token", sent.get(0).headers().getFirst("Authorization"));
    }

    @Test
    void theServiceTokenIsNotChangedForLaterCalls() {
        WorkflowServiceClient client = client();
        client.completeTask("task-3", "APPROVED", null, "admin-7", "reviewer-token");
        client.completeTask("task-4", "APPROVED", null, "admin-7", null);

        assertEquals("Bearer reviewer-token", sent.get(0).headers().getFirst("Authorization"));
        assertEquals("Bearer service-token", sent.get(1).headers().getFirst("Authorization"));
    }
}
