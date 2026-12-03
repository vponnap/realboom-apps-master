package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.InstanceTimeline;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.dto.TimelineEntry;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The recorded history of a request: who claimed, commented, decided and when, through to the outcome. */
@SpringBootTest
class InstanceTimelineIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String KEY = "timeline-test";
    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-onboarding-service", "SERVICE", List.of());

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         targetNamespace="http://rider.com/test">
                <process id="timeline-test" name="Timeline test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="check" name="Check" flowable:candidateUsers="alice" flowable:dueDate="PT8H"/>
                    <exclusiveGateway id="g"/>
                    <userTask id="final" name="Final"/>
                    <endEvent id="approved"/>
                    <endEvent id="rejected"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="check"/>
                    <sequenceFlow id="f2" sourceRef="check" targetRef="g"/>
                    <sequenceFlow id="f3" sourceRef="g" targetRef="final">
                        <conditionExpression xsi:type="tFormalExpression"><![CDATA[${decision == 'APPROVED'}]]></conditionExpression>
                    </sequenceFlow>
                    <sequenceFlow id="f4" sourceRef="g" targetRef="rejected">
                        <conditionExpression xsi:type="tFormalExpression"><![CDATA[${decision == 'REJECTED'}]]></conditionExpression>
                    </sequenceFlow>
                    <sequenceFlow id="f5" sourceRef="final" targetRef="approved"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private InstanceTimelineService timelines;
    @Autowired
    private RepositoryService repository;

    private static List<String> types(InstanceTimeline timeline) {
        return timeline.entries().stream().map(TimelineEntry::type).toList();
    }

    @Test
    void theHistoryRecordsWhoClaimedCommentedAndDecidedThroughToTheOutcome() {
        repository.createDeployment().addString("timeline-test.bpmn20.xml", BPMN).deploy();
        String instance = workflow.startProcessInstance(KEY,
                new StartProcessInstanceRequest("TEST", "subject-1", "http://localhost/none", null)).instanceId();

        TaskResponse check = workflow.findTasks(KEY, null, TaskView.ALL, ALICE).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
        workflow.claimTask(check.taskId(), ALICE);
        workflow.addComment(check.taskId(), "  Documents look fine  ", ALICE);
        assertEquals(1, workflow.commentsOf(check.taskId()).size());
        assertEquals("alice", workflow.commentsOf(check.taskId()).get(0).author());

        // Running: the open step is on the timeline and the instance is still active.
        InstanceTimeline running = timelines.timeline(instance);
        assertTrue(running.active());
        assertNull(running.outcome());
        assertEquals("TEST", running.subjectType());
        assertEquals("subject-1", running.subjectId());
        assertEquals(List.of("STARTED", "TASK_CREATED", "CLAIMED", "COMMENT"), types(running));

        // Onboarding-style: a service completes the step on behalf of a named reviewer.
        workflow.completeTask(check.taskId(),
                new CompleteTaskRequest(Map.of("decision", "APPROVED"), "reviewer-7", null), SERVICE);
        TaskResponse last = workflow.findTasks(KEY, null, TaskView.ALL, ALICE).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
        // A person completing it is always recorded as themselves, whatever the body says.
        workflow.completeTask(last.taskId(),
                new CompleteTaskRequest(Map.of("decision", "APPROVED", "reason", "All good"), "someone-else", null), ALICE);

        InstanceTimeline ended = timelines.timeline(instance);
        assertFalse(ended.active());
        assertEquals("APPROVED", ended.outcome());

        TimelineEntry first = ended.entries().stream()
                .filter(e -> "COMPLETED".equals(e.type()) && "Check".equals(e.taskName())).findFirst().orElseThrow();
        assertEquals("reviewer-7", first.actor());
        assertEquals("APPROVED", first.decision());
        assertFalse(first.slaBreached());
        assertTrue(first.durationMillis() >= 0);

        TimelineEntry second = ended.entries().stream()
                .filter(e -> "COMPLETED".equals(e.type()) && "Final".equals(e.taskName())).findFirst().orElseThrow();
        assertEquals("alice", second.actor());
        assertEquals("APPROVED", second.decision());

        assertTrue(ended.entries().stream().anyMatch(e -> "COMMENT".equals(e.type())
                && "Documents look fine".equals(e.text()) && "alice".equals(e.actor())));
        assertTrue(ended.entries().stream().anyMatch(e -> "COMMENT".equals(e.type())
                && "All good".equals(e.text()) && "alice".equals(e.actor())));
        assertEquals("ENDED", ended.entries().get(ended.entries().size() - 1).type());
    }
}
