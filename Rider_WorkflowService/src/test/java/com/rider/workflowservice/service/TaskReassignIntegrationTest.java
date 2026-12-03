package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.InstanceTimeline;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.dto.TimelineEntry;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/** Releasing a task back to its pool, and handing it to someone else; both end up in the history. */
@SpringBootTest
class TaskReassignIntegrationTest {

    private static final String KEY = "reassign-test";
    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal BOB = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal ROOT = AuthPrincipal.elevated("root", "ADMIN", List.of("ADMIN", "SUPER_ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-onboarding-service", "SERVICE", List.of());

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="reassign-test" name="Reassign test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="pooled" name="Pooled" flowable:candidateUsers="alice,bob"/>
                    <userTask id="direct" name="Direct" flowable:assignee="alice"/>
                    <userTask id="grouped" name="Grouped" flowable:candidateGroups="OPS"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="pooled"/>
                    <sequenceFlow id="f2" sourceRef="pooled" targetRef="direct"/>
                    <sequenceFlow id="f3" sourceRef="direct" targetRef="grouped"/>
                    <sequenceFlow id="f4" sourceRef="grouped" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private InstanceTimelineService timelines;
    @Autowired
    private RepositoryService repository;
    @MockBean
    private UamUserDirectory directory;

    private String start() {
        repository.createDeployment().addString("reassign-test.bpmn20.xml", BPMN).deploy();
        return workflow.startProcessInstance(KEY,
                new StartProcessInstanceRequest("TEST", "s-1", "http://localhost/none", null)).instanceId();
    }

    private TaskResponse task(String instance, AuthPrincipal viewer) {
        return workflow.findTasks(KEY, null, TaskView.ALL, viewer).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
    }

    @Test
    void aClaimedTaskCanBeReleasedBackToItsPoolOnlyByItsHolder() {
        String instance = start();
        TaskResponse pooled = task(instance, ALICE);
        workflow.claimTask(pooled.taskId(), ALICE);
        assertEquals("alice", task(instance, ALICE).assignee());

        assertThrows(ForbiddenException.class, () -> workflow.releaseTask(pooled.taskId(), BOB));
        assertThrows(ForbiddenException.class, () -> workflow.releaseTask(pooled.taskId(), SERVICE));

        workflow.releaseTask(pooled.taskId(), ALICE);
        assertNull(task(instance, ALICE).assignee());
        // Back in the pool: the other candidate can take it.
        workflow.claimTask(pooled.taskId(), BOB);
        assertEquals("bob", task(instance, ALICE).assignee());

        InstanceTimeline timeline = timelines.timeline(instance);
        assertTrue(timeline.entries().stream().anyMatch(e -> "RELEASED".equals(e.type()) && "alice".equals(e.actor())));
    }

    @Test
    void aTaskThatIsNotAssignedOrIsAssignedDirectlyCannotBeReleased() {
        String instance = start();
        TaskResponse pooled = task(instance, ALICE);
        assertThrows(WorkflowException.class, () -> workflow.releaseTask(pooled.taskId(), ALICE));

        workflow.completeTask(pooled.taskId(), new com.rider.workflowservice.dto.CompleteTaskRequest(java.util.Map.of()), ALICE);
        TaskResponse direct = task(instance, ALICE);
        assertEquals("alice", direct.assignee());
        assertThrows(WorkflowException.class, () -> workflow.releaseTask(direct.taskId(), ALICE));
    }

    @Test
    void aStepOfferedToARoleIsForItsHoldersOnly() {
        AuthPrincipal dave = new AuthPrincipal("dave", "ADMIN", List.of("ADMIN", "OPS"), "dave.k");
        AuthPrincipal erin = new AuthPrincipal("erin", "ADMIN", List.of("ADMIN", "SALES"), "erin.s");
        String instance = start();
        workflow.completeTask(task(instance, ALICE).taskId(), new com.rider.workflowservice.dto.CompleteTaskRequest(java.util.Map.of()), ALICE);
        workflow.completeTask(task(instance, ALICE).taskId(), new com.rider.workflowservice.dto.CompleteTaskRequest(java.util.Map.of()), ALICE);
        TaskResponse grouped = task(instance, ALICE);
        assertEquals(List.of("OPS"), grouped.candidateGroups());

        // A holder of the role sees it under My tasks and can take it; someone without it can do neither.
        assertTrue(workflow.findTasks(KEY, null, TaskView.MINE, dave).stream().anyMatch(t -> t.taskId().equals(grouped.taskId())));
        assertTrue(workflow.findTasks(KEY, null, TaskView.MINE, erin).stream().noneMatch(t -> t.taskId().equals(grouped.taskId())));
        assertThrows(ForbiddenException.class, () -> workflow.claimTask(grouped.taskId(), erin));
        workflow.claimTask(grouped.taskId(), dave);
        assertEquals("dave", task(instance, ALICE).assignee());
    }

    private static final String DEPARTMENT_BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="dept-test" name="Department test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="review" name="Review" flowable:candidateGroups="dept:SALES"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="review"/>
                    <sequenceFlow id="f2" sourceRef="review" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Test
    void aStepOfferedToADepartmentIsForItsMembersInTheRequestsOrganizationOnly() {
        when(directory.departmentMembers("org-1", "SALES")).thenReturn(new UamUserDirectory.DepartmentMembers(true, List.of("dave")));
        when(directory.departmentCodesOf("org-1", "dave")).thenReturn(List.of("SALES"));
        when(directory.departmentCodesOf("org-1", "erin")).thenReturn(List.of("HR"));
        when(directory.departmentCodesOf("org-2", "gina")).thenReturn(List.of("SALES"));
        AuthPrincipal dave = new AuthPrincipal("dave", "ADMIN", List.of("ADMIN"), "dave.k", false, "org-1");
        AuthPrincipal erin = new AuthPrincipal("erin", "ADMIN", List.of("ADMIN"), "erin.s", false, "org-1");
        AuthPrincipal gina = new AuthPrincipal("gina", "ADMIN", List.of("ADMIN"), "gina.p", false, "org-2");
        repository.createDeployment().addString("dept-test.bpmn20.xml", DEPARTMENT_BPMN).deploy();

        String instance = workflow.startProcessInstance("dept-test",
                new StartProcessInstanceRequest("TEST", "s-9", "http://localhost/none", null), null, "org-1").instanceId();
        TaskResponse review = workflow.findTasks("dept-test", null, TaskView.ALL, dave).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
        // The token the author wrote is made specific to the request's organization when the step opens.
        assertEquals(List.of("dept:org-1:SALES"), review.candidateGroups());

        assertTrue(workflow.findTasks("dept-test", null, TaskView.MINE, dave).stream().anyMatch(t -> t.taskId().equals(review.taskId())));
        assertTrue(workflow.findTasks("dept-test", null, TaskView.MINE, erin).stream().noneMatch(t -> t.taskId().equals(review.taskId())));
        // The same department code in another organization is another department.
        assertTrue(workflow.findTasks("dept-test", null, TaskView.MINE, gina).stream().noneMatch(t -> t.taskId().equals(review.taskId())));
        assertThrows(ForbiddenException.class, () -> workflow.claimTask(review.taskId(), erin));
        assertThrows(com.rider.workflowservice.exception.NotFoundException.class, () -> workflow.claimTask(review.taskId(), gina));   // another organization: the task looks absent
        workflow.claimTask(review.taskId(), dave);
    }

    @Test
    void aTaskCanBeHandedToAnotherUamUserByItsHolderOrASuperAdmin() {
        when(directory.lookup("carol")).thenReturn(UamUserDirectory.Lookup.FOUND);
        when(directory.lookup("ghost")).thenReturn(UamUserDirectory.Lookup.NOT_FOUND);
        when(directory.lookup("later")).thenReturn(UamUserDirectory.Lookup.UNAVAILABLE);
        String instance = start();
        TaskResponse pooled = task(instance, ALICE);
        workflow.claimTask(pooled.taskId(), ALICE);

        assertThrows(ForbiddenException.class, () -> workflow.reassignTask(pooled.taskId(), "carol", BOB));
        assertThrows(WorkflowException.class, () -> workflow.reassignTask(pooled.taskId(), "ghost", ALICE));
        assertThrows(com.railcab.resilient.DownstreamUnavailableException.class, () -> workflow.reassignTask(pooled.taskId(), "later", ALICE));
        assertThrows(WorkflowException.class, () -> workflow.reassignTask(pooled.taskId(), "alice", ALICE));

        workflow.reassignTask(pooled.taskId(), "carol", ALICE);
        assertEquals("carol", task(instance, ALICE).assignee());

        // alice no longer holds it, so only a super admin may move it again.
        assertThrows(ForbiddenException.class, () -> workflow.reassignTask(pooled.taskId(), "carol", ALICE));
        when(directory.lookup("dave")).thenReturn(UamUserDirectory.Lookup.FOUND);
        workflow.reassignTask(pooled.taskId(), "dave", ROOT);
        assertEquals("dave", task(instance, ALICE).assignee());

        List<TimelineEntry> moves = timelines.timeline(instance).entries().stream()
                .filter(e -> "REASSIGNED".equals(e.type())).toList();
        assertEquals(2, moves.size());
        assertEquals("carol", moves.get(0).text());
        assertEquals("alice", moves.get(0).actor());
        assertEquals("dave", moves.get(1).text());
        assertEquals("root", moves.get(1).actor());
    }
}
