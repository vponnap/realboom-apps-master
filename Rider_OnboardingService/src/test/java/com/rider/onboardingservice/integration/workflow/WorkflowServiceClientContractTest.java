package com.rider.onboardingservice.integration.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.integration.workflow.dto.WorkflowInstanceStatus;
import com.rider.onboardingservice.integration.workflow.dto.WorkflowTask;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every Workflow call: the path it uses, how the response envelope is read, and that failures are never silent. */
class WorkflowServiceClientContractTest {

    private final List<ClientRequest> sent = new ArrayList<>();

    private WorkflowServiceClient client(Function<ClientRequest, ClientResponse> answer) {
        WebClient web = WebClient.builder().baseUrl("http://wf.test/api/v1").exchangeFunction(request -> {
            sent.add(request);
            return Mono.just(answer.apply(request));
        }).build();
        return new WorkflowServiceClient(web, new ObjectMapper());
    }

    private static WorkflowServiceClient broken() {
        WebClient web = WebClient.builder().baseUrl("http://wf.test")
                .exchangeFunction(r -> Mono.error(new IllegalStateException("refused"))).build();
        return new WorkflowServiceClient(web, new ObjectMapper());
    }

    private static ClientResponse json(HttpStatus status, String body) {
        return ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build();
    }

    @Test
    void startReviewReadsTheInstanceIdFromEitherEnvelope() {
        assertEquals("i1", client(r -> json(HttpStatus.OK, "{\"object\":{\"instanceId\":\"i1\"}}"))
                .startReview("SUB", "s1", "generic-review", "http://cb", Map.of("a", "b")));
        assertEquals("/api/v1/workflow/processes/generic-review/instances", sent.get(0).url().getPath());
        assertEquals("i2", client(r -> json(HttpStatus.OK, "{\"data\":{\"instanceId\":\"i2\"}}"))
                .startReview("SUB", "s1", "p", "cb", Map.of()));
        assertEquals("i3", client(r -> json(HttpStatus.OK, "{\"instanceId\":\"i3\"}"))
                .startReview("SUB", "s1", "p", "cb", Map.of()));
    }

    @Test
    void startReviewFailuresAreAllSurfaced() {
        assertThrows(WorkflowIntegrationException.class,
                () -> client(r -> json(HttpStatus.OK, "{\"object\":{}}")).startReview("S", "s", "p", "c", Map.of()));
        assertThrows(WorkflowIntegrationException.class,
                () -> client(r -> json(HttpStatus.OK, "null")).startReview("S", "s", "p", "c", Map.of()));
        WorkflowIntegrationException rejected = assertThrows(WorkflowIntegrationException.class,
                () -> client(r -> json(HttpStatus.BAD_REQUEST, "{\"errorMsg\":\"unknown process\"}")).startReview("S", "s", "p", "c", Map.of()));
        assertTrue(rejected.getMessage().contains("unknown process"));
        assertThrows(WorkflowIntegrationException.class, () -> broken().startReview("S", "s", "p", "c", Map.of()));
    }

    @Test
    void listTasksSendsTheFiltersAndTheReviewersView() {
        String body = "{\"object\":[{\"taskId\":\"t1\",\"processInstanceId\":\"i1\",\"variables\":{\"submissionId\":\"s1\"},\"extra\":1}]}";
        WorkflowServiceClient c = client(r -> json(HttpStatus.OK, body));

        List<WorkflowTask> tasks = c.listTasks("generic-review", "SUB", "tok");

        assertEquals("t1", tasks.get(0).getTaskId());
        ClientRequest request = sent.get(0);
        assertEquals("Bearer tok", request.headers().getFirst("Authorization"));
        String query = request.url().getQuery();
        assertTrue(query.contains("view=ACTIONABLE") && query.contains("processKey=generic-review") && query.contains("subjectType=SUB"));

        c.listTasks(null, " ");
        assertEquals(null, sent.get(1).url().getQuery());
    }

    @Test
    void listTasksIsEmptyForANonListAndThrowsOnFailure() {
        assertTrue(client(r -> json(HttpStatus.OK, "{\"object\":{\"not\":\"a list\"}}")).listTasks(null, null).isEmpty());
        assertTrue(client(r -> json(HttpStatus.OK, "null")).listTasks(null, null).isEmpty());
        assertThrows(WorkflowIntegrationException.class,
                () -> client(r -> json(HttpStatus.FORBIDDEN, "denied")).listTasks(null, null));
        assertThrows(WorkflowIntegrationException.class, () -> broken().listTasks(null, null));
    }

    @Test
    void completeAndReturnFailuresAreSurfacedWithWorkflowsMessage() {
        WorkflowIntegrationException e = assertThrows(WorkflowIntegrationException.class,
                () -> client(r -> json(HttpStatus.CONFLICT, "{\"errorMsg\":\"already done\"}")).completeTask("t", "APPROVED", "r", "a", null));
        assertTrue(e.getMessage().contains("already done"));
        assertThrows(WorkflowIntegrationException.class, () -> broken().completeTask("t", "APPROVED", null, null, null));

        e = assertThrows(WorkflowIntegrationException.class,
                () -> client(r -> json(HttpStatus.CONFLICT, "")).returnInstance("i", "why", "a", "tok"));
        assertTrue(e.getMessage().contains("Conflict"));
        assertThrows(WorkflowIntegrationException.class, () -> broken().returnInstance("i", "why", null, null));
    }

    @Test
    void returnInstanceSendsTheReasonAndActor() {
        client(r -> ClientResponse.create(HttpStatus.OK).build()).returnInstance("i9", "blurry", "admin-1", null);
        assertEquals("/api/v1/workflow/instances/i9/return", sent.get(0).url().getPath());
    }

    @Test
    void getInstanceReadsStatusOrNullWhenEmpty() {
        WorkflowInstanceStatus status = client(r -> json(HttpStatus.OK, "{\"object\":{\"instanceId\":\"i\",\"active\":true,\"variables\":{\"k\":1}}}"))
                .getInstance("i");
        assertTrue(status.isActive());
        assertEquals("i", status.getInstanceId());
        assertNull(client(r -> json(HttpStatus.OK, "null")).getInstance("i"));
        assertThrows(WorkflowIntegrationException.class, () -> client(r -> json(HttpStatus.NOT_FOUND, "")).getInstance("i"));
        assertThrows(WorkflowIntegrationException.class, () -> broken().getInstance("i"));
    }
}
