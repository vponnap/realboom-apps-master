package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.DefinitionValidationResult;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.security.AuthPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reviews that run side by side (all must approve) and routes that depend on the application's data. */
@SpringBootTest
class ParallelAndDataRoutingIntegrationTest {

    private static final AuthPrincipal ROOT = AuthPrincipal.elevated("root", "ADMIN", List.of("SUPER_ADMIN"));

    private static final String PARALLEL = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         xmlns:flowable="http://flowable.org/bpmn"
                         xmlns:rider="http://rider.com/workflow/extensions"
                         targetNamespace="http://rider.com/workflow">
                <process id="parallel-test" name="Parallel test" isExecutable="true">
                    <startEvent id="start"/>
                    <parallelGateway id="fork"/>
                    <userTask id="legalCheck" name="Legal check"/>
                    <userTask id="financeCheck" name="Finance check"/>
                    <parallelGateway id="join"/>
                    <exclusiveGateway id="verdict"/>
                    <endEvent id="approved" rider:outcome="APPROVED">
                        <extensionElements><flowable:executionListener event="end" delegateExpression="${workflowCallbackListener}"/></extensionElements>
                    </endEvent>
                    <endEvent id="rejected" rider:outcome="REJECTED">
                        <extensionElements><flowable:executionListener event="end" delegateExpression="${workflowCallbackListener}"/></extensionElements>
                    </endEvent>
                    <sequenceFlow id="a1" sourceRef="start" targetRef="fork"/>
                    <sequenceFlow id="a2" sourceRef="fork" targetRef="legalCheck"/>
                    <sequenceFlow id="a3" sourceRef="fork" targetRef="financeCheck"/>
                    <sequenceFlow id="a4" sourceRef="legalCheck" targetRef="join"/>
                    <sequenceFlow id="a5" sourceRef="financeCheck" targetRef="join"/>
                    <sequenceFlow id="a6" sourceRef="join" targetRef="verdict"/>
                    <sequenceFlow id="a7" sourceRef="verdict" targetRef="approved">
                        <conditionExpression xsi:type="tFormalExpression"><![CDATA[${decision_legalCheck == 'APPROVED' && decision_financeCheck == 'APPROVED'}]]></conditionExpression>
                    </sequenceFlow>
                    <sequenceFlow id="a8" sourceRef="verdict" targetRef="rejected">
                        <conditionExpression xsi:type="tFormalExpression"><![CDATA[${decision_legalCheck != 'APPROVED' || decision_financeCheck != 'APPROVED'}]]></conditionExpression>
                    </sequenceFlow>
                </process>
            </definitions>
            """;

    private static final String BY_DATA = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         targetNamespace="http://rider.com/workflow">
                <process id="by-data-test" name="By data test" isExecutable="true">
                    <startEvent id="start"/>
                    <exclusiveGateway id="kind"/>
                    <userTask id="inspection" name="Vehicle inspection"/>
                    <userTask id="standard" name="Standard review"/>
                    <endEvent id="end"/>
                    <sequenceFlow id="b1" sourceRef="start" targetRef="kind"/>
                    <sequenceFlow id="b2" sourceRef="kind" targetRef="inspection">
                        <conditionExpression xsi:type="tFormalExpression"><![CDATA[${answer_vehicleType == 'SUV' || answer_seats > 6}]]></conditionExpression>
                    </sequenceFlow>
                    <sequenceFlow id="b3" sourceRef="kind" targetRef="standard">
                        <conditionExpression xsi:type="tFormalExpression"><![CDATA[${answer_vehicleType != 'SUV' && answer_seats <= 6}]]></conditionExpression>
                    </sequenceFlow>
                    <sequenceFlow id="b4" sourceRef="inspection" targetRef="end"/>
                    <sequenceFlow id="b5" sourceRef="standard" targetRef="end"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private ProcessDefinitionService definitions;
    @Autowired
    private InstanceTimelineService timelines;
    @MockBean
    private UamUserDirectory directory;

    private List<TaskResponse> open(String key, String instance) {
        return workflow.findTasks(key, null, TaskView.ALL, ROOT).stream().filter(t -> t.processInstanceId().equals(instance)).toList();
    }

    private void complete(TaskResponse task, String decision) {
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", decision)), ROOT);
    }

    @Test
    void bothParallelReviewsMustApproveAndEitherOneRejectingRejects() {
        DefinitionValidationResult check = definitions.validate(PARALLEL);
        assertTrue(check.valid(), () -> String.join(" | ", check.errors()));
        definitions.deploy(PARALLEL, "admin-1", "parallel test");

        // Both approve: the request is approved.
        String approved = workflow.startProcessInstance("parallel-test", new StartProcessInstanceRequest("T", "1", "http://localhost/none", null)).instanceId();
        List<TaskResponse> both = open("parallel-test", approved);
        assertEquals(2, both.size());
        both.forEach(t -> complete(t, "APPROVED"));
        assertTrue(!timelines.timeline(approved).active());
        assertEquals("APPROVED", timelines.timeline(approved).outcome());
        assertEquals("APPROVED", workflow.getInstance(approved).variables().get("decision_legalCheck"));

        // One rejects, the other approves (in either order): rejected, whichever finished last.
        String rejected = workflow.startProcessInstance("parallel-test", new StartProcessInstanceRequest("T", "2", "http://localhost/none", null)).instanceId();
        List<TaskResponse> pair = open("parallel-test", rejected);
        TaskResponse legal = pair.stream().filter(t -> "legalCheck".equals(t.taskKey())).findFirst().orElseThrow();
        TaskResponse finance = pair.stream().filter(t -> "financeCheck".equals(t.taskKey())).findFirst().orElseThrow();
        complete(legal, "REJECTED");
        complete(finance, "APPROVED");
        assertTrue(!timelines.timeline(rejected).active());
        Map<String, Object> variables = workflow.getInstance(rejected).variables();
        assertEquals("REJECTED", variables.get("decision_legalCheck"));
        assertEquals("APPROVED", variables.get("decision_financeCheck"));
        // Finance approved last, yet the request is rejected: the end event, not the last step, says how it ended.
        assertEquals("REJECTED", timelines.timeline(rejected).outcome());
        assertEquals("REJECTED", variables.get("decision"));
    }

    @Test
    void aFlowCanRouteOnAFormAnswerPassedAsAVariable() {
        DefinitionValidationResult check = definitions.validate(BY_DATA);
        assertTrue(check.valid(), () -> String.join(" | ", check.errors()));
        definitions.deploy(BY_DATA, "admin-1", "route by data");

        String suv = workflow.startProcessInstance("by-data-test", new StartProcessInstanceRequest("T", "1", "http://localhost/none",
                Map.of("answer_vehicleType", "SUV", "answer_seats", 5))).instanceId();
        assertEquals("Vehicle inspection", open("by-data-test", suv).get(0).taskName());

        String big = workflow.startProcessInstance("by-data-test", new StartProcessInstanceRequest("T", "2", "http://localhost/none",
                Map.of("answer_vehicleType", "SEDAN", "answer_seats", 7))).instanceId();
        assertEquals("Vehicle inspection", open("by-data-test", big).get(0).taskName());

        String plain = workflow.startProcessInstance("by-data-test", new StartProcessInstanceRequest("T", "3", "http://localhost/none",
                Map.of("answer_vehicleType", "SEDAN", "answer_seats", 4))).instanceId();
        assertEquals("Standard review", open("by-data-test", plain).get(0).taskName());
    }

    @Test
    void theStepVariableNameIsAlwaysUsableInACondition() {
        assertEquals("decision_legalCheck", StepVariables.decisionName("legalCheck"));
        assertEquals("decision_step_1_a", StepVariables.decisionName("step-1.a"));
    }
}
