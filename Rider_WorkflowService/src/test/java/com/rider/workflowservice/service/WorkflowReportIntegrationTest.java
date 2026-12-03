package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.dto.WorkflowReport;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The report counts what was decided, by whom, how long it took, and what missed its deadline. */
@SpringBootTest
class WorkflowReportIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String KEY = "report-test";
    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal BOB = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-onboarding-service", "SERVICE", List.of());

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         targetNamespace="http://rider.com/test">
                <process id="report-test" name="Report test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="check" name="Check" flowable:dueDate="PT0S"/>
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
    private WorkflowReportService reports;
    @Autowired
    private RepositoryService repository;

    private TaskResponse openTask(String instance) {
        return workflow.findTasks(KEY, null, TaskView.ALL, ALICE).stream()
                .filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
    }

    @Test
    void theReportCountsDecisionsPeopleDurationsAndMissedDeadlines() throws InterruptedException {
        repository.createDeployment().addString("report-test.bpmn20.xml", BPMN).deploy();
        Date before = new Date(System.currentTimeMillis() - 1000);

        // Request 1: approved at Check by alice, then at Final by bob.
        String one = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "1", "http://localhost/none", null)).instanceId();
        workflow.completeTask(openTask(one).taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED")), ALICE);
        workflow.completeTask(openTask(one).taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED")), BOB);
        // Request 2: rejected at Check, by a service acting for carol.
        String two = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "2", "http://localhost/none", null)).instanceId();
        workflow.completeTask(openTask(two).taskId(), new CompleteTaskRequest(Map.of("decision", "REJECTED"), "carol", null), SERVICE);
        // Request 3: returned to the applicant.
        String three = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "3", "http://localhost/none", null)).instanceId();
        workflow.returnInstance(three, "fix it", null, ALICE);
        // Request 4: still waiting at Check (its deadline already passed).
        String four = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "4", "http://localhost/none", null)).instanceId();
        Thread.sleep(50);

        WorkflowReport report = reports.report(before, new Date(System.currentTimeMillis() + 1000), KEY);

        assertEquals(4, report.totals().started());
        assertEquals(3, report.totals().finished());   // one approved, one rejected, one returned
        assertEquals(1, report.totals().approved());
        assertEquals(1, report.totals().rejected());
        assertEquals(1, report.totals().returned());
        assertEquals(1, report.totals().openTasks());
        assertEquals(1, report.totals().overdueOpenTasks());

        WorkflowReport.StepStats check = report.steps().stream().filter(s -> "check".equals(s.taskKey())).findFirst().orElseThrow();
        assertEquals(2, check.completed());
        assertEquals(2, check.withSla());
        assertEquals(2, check.breached());               // PT0S: both finished after their deadline
        WorkflowReport.StepStats last = report.steps().stream().filter(s -> "final".equals(s.taskKey())).findFirst().orElseThrow();
        assertEquals(1, last.completed());
        assertEquals(0, last.withSla());

        WorkflowReport.ReviewerStats alice = report.reviewers().stream().filter(r -> "alice".equals(r.userId())).findFirst().orElseThrow();
        assertEquals(1, alice.completed());
        assertEquals(1, alice.approved());
        WorkflowReport.ReviewerStats carol = report.reviewers().stream().filter(r -> "carol".equals(r.userId())).findFirst().orElseThrow();
        assertEquals(1, carol.rejected());
        assertTrue(report.reviewers().stream().anyMatch(r -> "bob".equals(r.userId()) && r.approved() == 1));
        // The returned request's cut-short step is nobody's completed work.
        assertEquals(3, report.reviewers().stream().mapToLong(WorkflowReport.ReviewerStats::completed).sum());

        WorkflowReport.OpenStepStats waiting = report.open().get(0);
        assertEquals("check", waiting.taskKey());
        assertEquals(1, waiting.open());
        assertEquals(1, waiting.overdue());
        workflow.returnInstance(four, "cleanup", null, ALICE);
    }

    @Test
    void periodsAreDatesInIndiaTimeOrIsoDateTimes() {
        assertNull(WorkflowReportService.parse(" ", false));
        // 2026-10-01 starts at 00:00 IST (18:30 UTC the day before); as an end it is the start of the next day.
        assertEquals("2026-09-30T18:30:00Z", WorkflowReportService.parse("2026-10-01", false).toInstant().toString());
        assertEquals("2026-10-01T18:30:00Z", WorkflowReportService.parse("2026-10-01", true).toInstant().toString());
        assertEquals("2026-10-01T10:00:00Z", WorkflowReportService.parse("2026-10-01T10:00:00Z", false).toInstant().toString());
        assertThrows(IllegalArgumentException.class, () -> WorkflowReportService.parse("yesterday", false));
    }
}
