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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A reviewer sends a request back to the applicant: the review ends, nothing is approved or rejected. */
@SpringBootTest
class InstanceReturnIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String KEY = "return-test";
    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal BOB = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-onboarding-service", "SERVICE", List.of());

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="return-test" name="Return test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="t" name="Verify documents" flowable:candidateUsers="alice"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                    <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private InstanceTimelineService timelines;
    @Autowired
    private RepositoryService repository;

    private String start() {
        repository.createDeployment().addString("return-test.bpmn20.xml", BPMN).deploy();
        return workflow.startProcessInstance(KEY,
                new StartProcessInstanceRequest("DRIVER", "s-1", "http://localhost/none", null)).instanceId();
    }

    @Test
    void aRequestReturnedByItsReviewerEndsWithTheReasonAndWhoReturnedIt() {
        String instance = start();

        workflow.returnInstance(instance, "  The licence photo is blurry  ", null, ALICE);

        InstanceTimeline timeline = timelines.timeline(instance);
        assertFalse(timeline.active());
        assertEquals("RETURNED", timeline.outcome());
        TimelineEntry returned = timeline.entries().stream().filter(e -> "RETURNED".equals(e.type())).findFirst().orElseThrow();
        assertEquals("alice", returned.actor());
        assertEquals("Verify documents", returned.taskName());
        assertTrue(timeline.entries().stream().anyMatch(e -> "COMMENT".equals(e.type())
                && "The licence photo is blurry".equals(e.text()) && "alice".equals(e.actor())));
        // The cut-short step was not completed by anyone.
        assertTrue(timeline.entries().stream().noneMatch(e -> "COMPLETED".equals(e.type())));
        assertEquals("ENDED", timeline.entries().get(timeline.entries().size() - 1).type());
        // No longer an open task.
        assertTrue(workflow.findTasks(KEY, null, TaskView.ALL, ALICE).stream().noneMatch(t -> t.processInstanceId().equals(instance)));
    }

    @Test
    void onlyThoseWhoMayActOnTheStepCanReturnItAndAFinishedRequestCannotBeReturned() {
        String instance = start();

        assertThrows(ForbiddenException.class, () -> workflow.returnInstance(instance, "no", null, BOB));

        // Onboarding's buttons: the service acts for a named reviewer.
        workflow.returnInstance(instance, "Missing page 2", "reviewer-9", SERVICE);
        InstanceTimeline timeline = timelines.timeline(instance);
        assertEquals("reviewer-9", timeline.entries().stream().filter(e -> "RETURNED".equals(e.type())).findFirst().orElseThrow().actor());

        assertThrows(WorkflowException.class, () -> workflow.returnInstance(instance, "again", null, ALICE));
    }

    @Test
    void theReferenceTheStarterGaveShowsInTheHistory() {
        repository.createDeployment().addString("return-test.bpmn20.xml", BPMN).deploy();
        String instance = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("DRIVER", "s-2",
                "http://localhost/none", java.util.Map.of("reference", "DRV-2026-000042"))).instanceId();

        assertEquals("DRV-2026-000042", timelines.timeline(instance).reference());
        assertEquals("s-2", timelines.timeline(instance).subjectId());
    }

    @Test
    void aRunningRequestStillShowsItsOpenStepUntilReturned() {
        String instance = start();
        TaskResponse open = workflow.findTasks(KEY, null, TaskView.ALL, ALICE).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
        assertEquals("Verify documents", open.taskName());
        assertTrue(timelines.timeline(instance).active());
    }
}
