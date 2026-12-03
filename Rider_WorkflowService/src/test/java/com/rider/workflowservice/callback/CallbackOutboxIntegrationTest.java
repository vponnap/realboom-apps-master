package com.rider.workflowservice.callback;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.service.TaskView;
import com.rider.workflowservice.service.UamUserDirectory;
import com.rider.workflowservice.service.WorkflowService;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The end-of-flow callback is saved with the completion, delivered after commit, retried with backoff while the owner is
 * down, and ends up visibly FAILED when it never gets through. The owner is a mock; everything else is the real engine.
 */
@SpringBootTest
class CallbackOutboxIntegrationTest {

    private static final String KEY = "outbox-test";
    private static final String URL = "http://owner.test/api/internal/workflow-callback";
    private static final AuthPrincipal SERVICE = new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, List.of(AuthPrincipal.SERVICE_ROLE));

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="outbox-test" name="Outbox test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="t" name="Check" flowable:candidateUsers="alice"/>
                    <endEvent id="e">
                        <extensionElements>
                            <flowable:executionListener event="end" delegateExpression="${workflowCallbackListener}"/>
                        </extensionElements>
                    </endEvent>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                    <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private RepositoryService repository;
    @Autowired
    private CallbackOutboxService outbox;
    @Autowired
    private CallbackRepository callbacks;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transactions;
    @MockBean
    private CallbackDeliveryClient client;
    @MockBean
    private UamUserDirectory uam;

    private String startAndComplete(String decision) {
        repository.createDeployment().addString("outbox-test.bpmn20.xml", BPMN).deploy();
        String instance = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "subject-1", URL, null)).instanceId();
        TaskResponse task = workflow.findTasks(KEY, null, TaskView.ALL, SERVICE).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", decision)), SERVICE);
        return instance;
    }

    private CallbackRecord only(String instance) {
        List<CallbackRecord> rows = callbacks.findByInstance(instance);
        assertEquals(1, rows.size(), "exactly one callback is saved per completed instance");
        return rows.get(0);
    }

    private static void await(Supplier<Boolean> condition) throws InterruptedException {
        long until = System.currentTimeMillis() + 8_000;
        while (!condition.get()) {
            if (System.currentTimeMillis() > until) {
                throw new AssertionError("condition not met in time");
            }
            Thread.sleep(25);
        }
    }

    private void makeDue(String id) {
        jdbc.update("UPDATE workflow_callbacks SET next_attempt_at = ? WHERE id = ? AND status = 'PENDING'",
                new Timestamp(System.currentTimeMillis() - 1_000), id);
    }

    @Test
    void completingTheFlowSavesTheCallbackAndDeliversItAfterCommitWithAnIdempotencyKey() throws Exception {
        when(client.deliver(any(), any(), any(), any())).thenReturn(CallbackDeliveryClient.DeliveryResult.ok());

        String instance = startAndComplete("APPROVED");

        verify(client, timeout(8_000)).deliver(eq(URL), eq(instance + ":APPROVED"), contains("\"decision\":\"APPROVED\""), any());
        await(() -> CallbackConstants.STATUS_DELIVERED.equals(only(instance).status()));
        CallbackRecord row = only(instance);
        assertEquals(1, row.attempts());
        assertTrue(row.deliveredAt() != null);
    }

    @Test
    void anOwnerThatIsDownIsRetriedWithBackoffAndTheSameKeyUntilItAnswers() throws Exception {
        when(client.deliver(any(), any(), any(), any()))
                .thenReturn(CallbackDeliveryClient.DeliveryResult.failed("Owner not reachable (TIMEOUT)"))
                .thenReturn(CallbackDeliveryClient.DeliveryResult.ok());

        String instance = startAndComplete("REJECTED");

        await(() -> only(instance).attempts() >= 1 && only(instance).lastError() != null);
        CallbackRecord first = only(instance);
        assertEquals(CallbackConstants.STATUS_PENDING, first.status(), "a failed attempt keeps the callback pending");
        assertTrue(first.nextAttemptAt().getTime() > System.currentTimeMillis(), "the next try is scheduled in the future");

        makeDue(first.id());
        assertTrue(outbox.processDue() >= 1);

        CallbackRecord done = only(instance);
        assertEquals(CallbackConstants.STATUS_DELIVERED, done.status());
        assertEquals(2, done.attempts());
        verify(client, org.mockito.Mockito.times(2)).deliver(eq(URL), eq(instance + ":REJECTED"), any(), any());
    }

    @Test
    void aCallbackThatNeverGetsThroughEndsUpFailedAndVisible() throws Exception {
        when(client.deliver(any(), any(), any(), any())).thenReturn(CallbackDeliveryClient.DeliveryResult.failed("Owner answered HTTP 503"));

        String instance = startAndComplete("APPROVED");

        for (int i = 0; i < 10 && !CallbackConstants.STATUS_FAILED.equals(only(instance).status()); i++) {
            await(() -> only(instance).attempts() >= 1);
            makeDue(only(instance).id());
            outbox.processDue();
        }

        CallbackRecord row = only(instance);
        assertEquals(CallbackConstants.STATUS_FAILED, row.status());
        assertEquals(6, row.attempts(), "the default is six attempts");
        assertEquals("Owner answered HTTP 503", row.lastError());
        assertTrue(outbox.failed(50).stream().anyMatch(r -> r.id().equals(row.id())), "visible through the failed list");
        assertEquals(0, outbox.processDue(), "a FAILED callback is not retried again");
    }

    @Test
    void aCompletionThatRollsBackLeavesNoCallbackAndSendsNothing() throws Exception {
        String[] id = new String[1];
        transactions.executeWithoutResult(status -> {
            id[0] = outbox.enqueue("rolled-back-instance", "APPROVED", URL, "{}", null);
            status.setRollbackOnly();
        });

        assertTrue(callbacks.find(id[0]).isEmpty(), "nothing is saved when the transaction rolls back");
        Thread.sleep(300);
        verify(client, never()).deliver(any(), eq("rolled-back-instance:APPROVED"), any(), any());
    }

    @Test
    void waitsDoubleAfterEachFailureUpToADay() {
        long first = outbox.backoffMillis(1);
        assertEquals(first * 2, outbox.backoffMillis(2));
        assertEquals(first * 4, outbox.backoffMillis(3));
        assertEquals(CallbackConstants.MAX_BACKOFF_MILLIS, outbox.backoffMillis(40));
    }

    @Test
    void theKeyNamesTheInstanceAndTheDecision() {
        assertEquals("i-1:APPROVED", CallbackOutboxService.idempotencyKey("i-1", "APPROVED"));
        assertEquals("i-1:NONE", CallbackOutboxService.idempotencyKey("i-1", null));
    }
}
