package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the real Flowable queries (H2) behind the Mine / Unassigned views, claim and complete checks. */
@SpringBootTest
class TaskAssignmentIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String KEY = "assignment-test";
    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal BOB = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-onboarding-service", "SERVICE", List.of());

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="assignment-test" name="Assignment test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="offered" name="Offered" flowable:candidateUsers="alice,carol" flowable:dueDate="PT8H"/>
                    <userTask id="assigned" name="Assigned" flowable:assignee="alice"/>
                    <userTask id="open" name="Open"/>
                    <userTask id="byRole" name="By role" flowable:candidateGroups="KYC_REVIEWER,MANAGER"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="offered"/>
                    <sequenceFlow id="f2" sourceRef="offered" targetRef="assigned"/>
                    <sequenceFlow id="f3" sourceRef="assigned" targetRef="open"/>
                    <sequenceFlow id="f4" sourceRef="open" targetRef="byRole"/>
                    <sequenceFlow id="f5" sourceRef="byRole" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private RepositoryService repository;

    private void deploy() {
        repository.createDeployment().addString("assignment-test.bpmn20.xml", BPMN).deploy();
    }

    private TaskResponse onlyTask(AuthPrincipal viewer, TaskView view, String instanceId) {
        List<TaskResponse> tasks = workflow.findTasks(KEY, null, view, viewer).stream()
                .filter(t -> t.processInstanceId().equals(instanceId)).toList();
        assertEquals(1, tasks.size());
        return tasks.get(0);
    }

    private String start(String subjectId) {
        return workflow.startProcessInstance(KEY,
                new StartProcessInstanceRequest("TEST", subjectId, "http://localhost/none", null)).instanceId();
    }

    @Test
    void offeredTasksShowUnderMineForCandidatesOnly() {
        deploy();
        String instance = start("offered-1");

        TaskResponse seen = onlyTask(ALICE, TaskView.MINE, instance);
        assertEquals("Offered", seen.taskName());
        // The step's own SLA (PT8H) becomes the task's deadline, about 8 hours after it was created.
        assertNotNull(seen.dueDate());
        long hours = (seen.dueDate().getTime() - seen.createdAt().getTime()) / 3_600_000L;
        assertEquals(8, hours);
        assertFalse(seen.overdue());
        assertTrue(workflow.findTasks(KEY, null, TaskView.OVERDUE, ALICE).stream()
                .noneMatch(t -> t.processInstanceId().equals(instance)));
        assertEquals(List.of("alice", "carol"), seen.candidateUsers().stream().sorted().toList());
        assertNull(seen.assignee());

        assertTrue(workflow.findTasks(KEY, null, TaskView.MINE, BOB).stream()
                .noneMatch(t -> t.processInstanceId().equals(instance)));
        assertTrue(workflow.findTasks(KEY, null, TaskView.MINE, SERVICE).isEmpty());
        onlyTask(BOB, TaskView.ALL, instance);
        onlyTask(BOB, TaskView.UNASSIGNED, instance);
    }

    @Test
    void aNonCandidateCannotClaimOrCompleteButACandidateCan() {
        deploy();
        String instance = start("offered-2");
        TaskResponse task = onlyTask(ALICE, TaskView.ALL, instance);

        assertThrows(ForbiddenException.class, () -> workflow.claimTask(task.taskId(), BOB));
        assertThrows(ForbiddenException.class,
                () -> workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of()), BOB));

        workflow.claimTask(task.taskId(), ALICE);
        TaskResponse claimed = onlyTask(ALICE, TaskView.MINE, instance);
        assertEquals("alice", claimed.assignee());
        assertTrue(workflow.findTasks(KEY, null, TaskView.UNASSIGNED, ALICE).stream()
                .noneMatch(t -> t.processInstanceId().equals(instance)));
    }

    @Test
    void theTaskListIsPagedNewestFirstWithAFullTotal() {
        deploy();
        for (int i = 0; i < 3; i++) {
            start("paged-" + i);
        }
        WorkflowService.TaskPage all = workflow.findTaskPage(KEY, null, TaskView.ALL, ALICE, null, null);
        assertTrue(all.total() >= 3);
        assertEquals(all.total(), all.tasks().size());

        WorkflowService.TaskPage first = workflow.findTaskPage(KEY, null, TaskView.ALL, ALICE, 0, 2);
        WorkflowService.TaskPage second = workflow.findTaskPage(KEY, null, TaskView.ALL, ALICE, 1, 2);
        assertEquals(2, first.tasks().size());
        assertEquals(all.total(), first.total());
        assertEquals(all.total(), second.total());
        assertTrue(first.tasks().stream().noneMatch(t -> second.tasks().stream().anyMatch(o -> o.taskId().equals(t.taskId()))));
        assertEquals(all.tasks().get(0).taskId(), first.tasks().get(0).taskId());
        assertFalse(first.tasks().get(0).createdAt().before(first.tasks().get(1).createdAt()));
    }

    @Test
    void completingAnAssignedTaskIsRestrictedToItsAssignee() {
        deploy();
        String instance = start("flow-3");
        TaskResponse offered = onlyTask(ALICE, TaskView.ALL, instance);

        workflow.completeTask(offered.taskId(), new CompleteTaskRequest(Map.of()), ALICE);

        TaskResponse assigned = onlyTask(ALICE, TaskView.ALL, instance);
        assertEquals("Assigned", assigned.taskName());
        assertEquals("alice", assigned.assignee());
        assertThrows(ForbiddenException.class,
                () -> workflow.completeTask(assigned.taskId(), new CompleteTaskRequest(Map.of()), BOB));

        // A backend service (Onboarding's buttons) is not subject to the check.
        workflow.completeTask(assigned.taskId(), new CompleteTaskRequest(Map.of()), SERVICE);

        TaskResponse open = onlyTask(BOB, TaskView.ALL, instance);
        assertEquals("Open", open.taskName());
        workflow.completeTask(open.taskId(), new CompleteTaskRequest(Map.of()), BOB);

        // The last step is offered to the holders of a UAM role, not to named users.
        TaskResponse byRole = onlyTask(ALICE, TaskView.ALL, instance);
        assertEquals(List.of("KYC_REVIEWER", "MANAGER"), byRole.candidateGroups().stream().sorted().toList());
        AuthPrincipal dave = new AuthPrincipal("dave", "USER", List.of("USER", "KYC_REVIEWER"));
        assertTrue(workflow.findTasks(KEY, null, TaskView.MINE, BOB).stream()
                .noneMatch(t -> t.processInstanceId().equals(instance)));
        onlyTask(dave, TaskView.MINE, instance);
        assertThrows(ForbiddenException.class,
                () -> workflow.completeTask(byRole.taskId(), new CompleteTaskRequest(Map.of()), BOB));
        workflow.completeTask(byRole.taskId(), new CompleteTaskRequest(Map.of()), dave);
        assertTrue(workflow.findTasks(KEY, null, TaskView.ALL, BOB).stream()
                .noneMatch(t -> t.processInstanceId().equals(instance)));
    }
}
