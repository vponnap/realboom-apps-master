package com.rider.onboardingservice.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.integration.provisioning.DriverProfileDetails;
import com.rider.onboardingservice.integration.provisioning.ProfileCreationException;
import com.rider.onboardingservice.integration.provisioning.ProvisioningException;
import com.rider.onboardingservice.integration.provisioning.UserProvisioningClient;
import com.rider.onboardingservice.integration.workflow.WorkflowIntegrationException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

/**
 * What may be repeated when a downstream answers 503: reads and idempotent profile creation are retried, while
 * anything that creates or changes state without a key (review start, task completion, UAM register) is sent once.
 */
class OutboundResilienceTest {

    private static final String REGISTERED = "{\"success\":true,\"responseObject\":{\"userId\":\"user-1\"}}";

    /** A downstream that answers the given statuses in order (the last one repeats), counting the calls it gets. */
    private static WebClient answering(AtomicInteger calls, List<HttpStatus> statuses, String okBody) {
        ExchangeFunction exchange = request -> {
            int n = calls.getAndIncrement();
            HttpStatus status = statuses.get(Math.min(n, statuses.size() - 1));
            ClientResponse.Builder response = ClientResponse.create(status);
            if (status.is2xxSuccessful() && okBody != null) {
                response.header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(okBody);
            }
            return Mono.just(response.build());
        };
        return WebClient.builder().baseUrl("http://downstream.test").exchangeFunction(exchange).build();
    }

    @Test
    void uamRegistrationIsNeverRepeatedSoAnAmbiguousFailureCannotCreateTwoAccounts() {
        AtomicInteger calls = new AtomicInteger();
        UserProvisioningClient client = new UserProvisioningClient(
                answering(calls, List.of(HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK), REGISTERED), mock(WebClient.class), mock(WebClient.class));

        assertThrows(ProvisioningException.class, () -> client.registerUamUser("Asha", "9876543210", "a@b.c", "CUSTOMER"));
        assertEquals(1, calls.get());
    }

    @Test
    void profileCreationIsRetriedBecauseARepeatIsAnAlreadyExistsAnswer() {
        AtomicInteger calls = new AtomicInteger();
        UserProvisioningClient client = new UserProvisioningClient(mock(WebClient.class),
                answering(calls, List.of(HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.CREATED), null), mock(WebClient.class));

        assertDoesNotThrow(() -> client.createCustomerProfile("user-1", "Asha", "9876543210", "a@b.c", "Mumbai"));
        assertEquals(2, calls.get());
    }

    @Test
    void aProfileServiceThatStaysDownEndsInAProfileCreationFailureCarryingTheUserId() {
        AtomicInteger calls = new AtomicInteger();
        UserProvisioningClient client = new UserProvisioningClient(mock(WebClient.class), mock(WebClient.class),
                answering(calls, List.of(HttpStatus.SERVICE_UNAVAILABLE), null));

        ProfileCreationException failure = assertThrows(ProfileCreationException.class,
                () -> client.createDriverProfile("user-2", "Ravi", "9876543210", "r@b.c", "CAB_ECONOMY", "KA01AB1234", DriverProfileDetails.NONE));
        assertEquals("user-2", failure.getUserId());
        assertEquals(2, calls.get(), "retried once, then gave up");
    }

    @Test
    void reviewStartAndTaskCompletionAreSentOnceButReadsAreRetried() {
        AtomicInteger writes = new AtomicInteger();
        WorkflowServiceClient writer = new WorkflowServiceClient(answering(writes, List.of(HttpStatus.SERVICE_UNAVAILABLE), null), new ObjectMapper());
        assertThrows(WorkflowIntegrationException.class, () -> writer.startReview("ONBOARDING_SUBMISSION", "s1", "generic-review", "http://cb", java.util.Map.of()));
        assertThrows(WorkflowIntegrationException.class, () -> writer.completeTask("t1", "APPROVED", null, "admin", null));
        assertEquals(2, writes.get(), "one call each, no repeats");

        AtomicInteger reads = new AtomicInteger();
        WorkflowServiceClient reader = new WorkflowServiceClient(
                answering(reads, List.of(HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK), "{\"instanceId\":\"i1\",\"active\":true}"), new ObjectMapper());
        assertEquals("i1", reader.getInstance("i1").getInstanceId());
        assertEquals(2, reads.get());
    }

    @Test
    void theCorrelationIdIsCarriedOnOutboundCalls() {
        List<String> seen = new ArrayList<>();
        WebClient web = WebClient.builder().baseUrl("http://downstream.test")
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .exchangeFunction(request -> {
                    seen.add(request.headers().getFirst(com.railcab.resilient.CorrelationIdPropagation.HEADER));
                    return Mono.just(ClientResponse.create(HttpStatus.OK).build());
                }).build();
        org.slf4j.MDC.put(com.railcab.resilient.CorrelationIdPropagation.MDC_KEY, "corr-42");
        try {
            web.get().uri("/x").retrieve().toBodilessEntity().block();
        } finally {
            org.slf4j.MDC.remove(com.railcab.resilient.CorrelationIdPropagation.MDC_KEY);
        }
        assertEquals(List.of("corr-42"), seen);
    }
}
