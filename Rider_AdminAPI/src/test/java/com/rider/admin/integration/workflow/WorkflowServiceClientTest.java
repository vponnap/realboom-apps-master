package com.rider.admin.integration.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.integration.workflow.dto.WorkflowInstanceStatus;
import com.rider.admin.integration.workflow.dto.WorkflowTask;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Workflow engine client: both envelope shapes, completion payloads and the error contract. */
class WorkflowServiceClientTest {

    private static WorkflowServiceClient client(StubWebClient stub) {
        return new WorkflowServiceClient(stub.client(), new ObjectMapper(), StubWebClient.callers());
    }

    @Test
    void startReviewReadsTheInstanceIdFromEitherEnvelopeOrTheRawBody() {
        for (String body : List.of("{\"status\":\"OK\",\"object\":{\"instanceId\":\"i-1\"}}", "{\"data\":{\"instanceId\":\"i-1\"}}", "{\"instanceId\":\"i-1\"}")) {
            StubWebClient stub = StubWebClient.always(Reply.ok(body));
            String id = client(stub).startReview("SUPPORT_TICKET", "t1", "generic-review", "http://cb", Map.of("k", "v"));
            assertThat(id).isEqualTo("i-1");
            assertThat(stub.last()).isEqualTo("POST /workflow/processes/generic-review/instances");
            assertThat(stub.bodyOf(stub.seen().get(0))).contains("SUPPORT_TICKET").contains("http://cb");
        }
    }

    @Test
    void startReviewWithoutAnInstanceIdOrWithAnEmptyBodyIsAnIntegrationFailure() {
        assertThatThrownBy(() -> client(StubWebClient.always(Reply.ok("{\"object\":{}}"))).startReview("S", "t", "p", "cb", Map.of()))
                .isInstanceOf(WorkflowIntegrationException.class).hasMessageContaining("instanceId");
        assertThatThrownBy(() -> client(StubWebClient.always(Reply.ok(""))).startReview("S", "t", "p", "cb", Map.of()))
                .isInstanceOf(WorkflowIntegrationException.class);
    }

    @Test
    void listTasksSendsOnlyProvidedFiltersAndMapsTasks() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"object\":[{\"taskId\":\"k1\",\"processInstanceId\":\"i1\","
                + "\"createdAt\":\"2026-06-01T00:00:00Z\",\"variables\":{\"ticketId\":\"t1\"},\"extra\":1}]}"));

        List<WorkflowTask> tasks = client(stub).listTasks("generic-review", "SUPPORT_TICKET");

        assertThat(stub.last()).isEqualTo("GET /workflow/tasks?processKey=generic-review&subjectType=SUPPORT_TICKET");
        assertThat(tasks).singleElement().satisfies(t -> {
            assertThat(t.getTaskId()).isEqualTo("k1");
            assertThat(t.getVariables()).containsEntry("ticketId", "t1");
        });
        client(stub).listTasks(null, " ");
        assertThat(stub.last()).isEqualTo("GET /workflow/tasks");
    }

    @Test
    void listTasksThatIsNotAListIsEmptyButRejectionAndOutageAreErrors() {
        assertThat(client(StubWebClient.always(Reply.ok("{\"object\":{\"x\":1}}"))).listTasks("p", "s")).isEmpty();
        assertThatThrownBy(() -> client(StubWebClient.always(Reply.status(HttpStatus.BAD_REQUEST))).listTasks("p", "s"))
                .isInstanceOf(WorkflowIntegrationException.class).hasMessageContaining("Unable to list review tasks");
        assertThatThrownBy(() -> client(StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE))).listTasks("p", "s"))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void completeTaskSendsTheDecisionAndOptionalReason() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        client(stub).completeTask("k1", "REJECTED", "unclear");
        assertThat(stub.last()).isEqualTo("POST /workflow/tasks/k1/complete");
        assertThat(stub.bodyOf(stub.seen().get(0))).contains("\"decision\":\"REJECTED\"").contains("\"reason\":\"unclear\"");

        client(stub).completeTask("k1", "APPROVED", " ");
        assertThat(stub.bodyOf(stub.seen().get(1))).contains("APPROVED").doesNotContain("reason");
    }

    @Test
    void completeTaskRejectionIsAnIntegrationFailureAndIsNotRetried() {
        StubWebClient stub = StubWebClient.always(Reply.status(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> client(stub).completeTask("k1", "APPROVED", null))
                .isInstanceOf(WorkflowIntegrationException.class).hasMessageContaining("Unable to complete review task");
        assertThat(stub.seen()).hasSize(1);
    }

    @Test
    void getInstanceMapsTheStatusAndHandlesEmptyAndFailure() {
        StubWebClient ok = StubWebClient.always(Reply.ok("{\"object\":{\"instanceId\":\"i1\",\"active\":true,\"variables\":{\"a\":1}}}"));
        WorkflowInstanceStatus status = client(ok).getInstance("i1");
        assertThat(status.getInstanceId()).isEqualTo("i1");
        assertThat(status.isActive()).isTrue();
        assertThat(ok.last()).isEqualTo("GET /workflow/instances/i1");

        assertThat(client(StubWebClient.always(Reply.ok(""))).getInstance("i1")).isNull();
        assertThatThrownBy(() -> client(StubWebClient.always(Reply.status(HttpStatus.NOT_FOUND))).getInstance("i1"))
                .isInstanceOf(WorkflowIntegrationException.class).hasMessageContaining("Unable to fetch workflow instance status");
        assertThatThrownBy(() -> client(StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE))).getInstance("i1"))
                .isInstanceOf(riderException.class);
    }
}
