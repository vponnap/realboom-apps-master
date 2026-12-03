package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Finding tasks by reference / request id / step / date, only the ones a reviewer may act on, and requests by reference. */
@SpringBootTest
class TaskSearchIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String KEY = "search-test";
    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal BOB = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal ROOT = AuthPrincipal.elevated("root", "ADMIN", List.of("ADMIN", "SUPER_ADMIN"));

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="search-test" name="Search test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="onlyAlice" name="Licence check" flowable:candidateUsers="alice"/>
                    <userTask id="anyone" name="Photo check"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="onlyAlice"/>
                    <sequenceFlow id="f2" sourceRef="onlyAlice" targetRef="anyone"/>
                    <sequenceFlow id="f3" sourceRef="anyone" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private RepositoryService repository;

    private String start(String subjectId, String reference) {
        repository.createDeployment().addString("search-test.bpmn20.xml", BPMN).deploy();
        return workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("DRIVER", subjectId, "http://localhost/none",
                reference == null ? null : Map.of("reference", reference))).instanceId();
    }

    private List<String> instancesOf(WorkflowService.TaskPage page) {
        return page.tasks().stream().map(TaskResponse::processInstanceId).toList();
    }

    @Test
    void tasksCanBeFoundByReferenceRequestIdStepAndDate() {
        String one = start("applicant-aaa", "DRV-2026-000101");
        String two = start("applicant-bbb", "DRV-2026-000102");

        assertEquals(List.of(one), instancesOf(workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("000101", null, null, null))));
        assertEquals(List.of(two), instancesOf(workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("APPLICANT-BBB", null, null, null))));   // request id, any case
        assertEquals(2, workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("DRV-2026-0001", null, null, null)).tasks().size());
        assertTrue(workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("no-such-thing", null, null, null)).tasks().isEmpty());

        assertEquals(2, workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("DRV-2026-0001", "licence", null, null)).tasks().size());
        assertTrue(workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("DRV-2026-0001", "photo", null, null)).tasks().isEmpty());   // those requests are not there yet

        Date past = new Date(System.currentTimeMillis() - 3_600_000);
        Date future = new Date(System.currentTimeMillis() + 3_600_000);
        assertEquals(2, workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("DRV-2026-0001", null, past, future)).tasks().size());
        assertTrue(workflow.findTaskPage(KEY, null, TaskView.ALL, ROOT, null, null,
                new TaskFilter("DRV-2026-0001", null, future, null)).tasks().isEmpty());
    }

    @Test
    void filtersCombineWithTheMineViewAndPaging() {
        start("applicant-ccc", "DRV-2026-000201");
        start("applicant-ddd", "DRV-2026-000202");

        WorkflowService.TaskPage page = workflow.findTaskPage(KEY, null, TaskView.MINE, ALICE, 0, 1,
                new TaskFilter("DRV-2026-0002", null, null, null));
        assertEquals(2, page.total());
        assertEquals(1, page.tasks().size());
        assertTrue(workflow.findTaskPage(KEY, null, TaskView.MINE, BOB, null, null,
                new TaskFilter("DRV-2026-0002", null, null, null)).tasks().isEmpty());
    }

    @Test
    void theActionableViewKeepsOnlyWhatTheCallerMayDo() {
        String instance = start("applicant-eee", "DRV-2026-000301");

        // Offered only to alice: bob may not act on it, a super admin may.
        assertTrue(instancesOf(workflow.findTaskPage(KEY, null, TaskView.ACTIONABLE, ALICE, null, null)).contains(instance));
        assertTrue(!instancesOf(workflow.findTaskPage(KEY, null, TaskView.ACTIONABLE, BOB, null, null)).contains(instance));
        assertTrue(instancesOf(workflow.findTaskPage(KEY, null, TaskView.ACTIONABLE, ROOT, null, null)).contains(instance));

        // After alice's step the next one is open to everyone, so bob sees it.
        TaskResponse first = workflow.findTasks(KEY, null, TaskView.ALL, ALICE).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
        workflow.completeTask(first.taskId(), new com.rider.workflowservice.dto.CompleteTaskRequest(Map.of()), ALICE);
        assertTrue(instancesOf(workflow.findTaskPage(KEY, null, TaskView.ACTIONABLE, BOB, null, null)).contains(instance));

        // Paging works on the filtered list, and the total is the filtered count.
        WorkflowService.TaskPage paged = workflow.findTaskPage(KEY, null, TaskView.ACTIONABLE, BOB, 0, 1);
        assertEquals(1, paged.tasks().size());
        assertTrue(paged.total() >= 1);
    }

    @Test
    void aRequestIsFoundByItsReferenceAndTheNewestRoundWins() throws InterruptedException {
        String first = start("applicant-fff", "DRV-2026-000401");
        Thread.sleep(20);
        String second = start("applicant-fff", "DRV-2026-000401");

        assertEquals(second, workflow.findInstanceByReference(" DRV-2026-000401 "));
        assertTrue(!first.equals(workflow.findInstanceByReference("DRV-2026-000401")));
        assertThrows(NotFoundException.class, () -> workflow.findInstanceByReference("DRV-1999-000000"));
        assertThrows(NotFoundException.class, () -> workflow.findInstanceByReference("  "));
    }
}
