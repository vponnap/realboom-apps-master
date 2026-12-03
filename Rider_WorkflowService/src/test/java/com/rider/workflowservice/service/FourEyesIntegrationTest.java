package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The generic four-eyes rule: with fourEyes=true the maker can never claim, decide or be given the step. */
@SpringBootTest
class FourEyesIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String KEY = "four-eyes-test";
    private static final String MESSAGE = "You made this request, so someone else must review it.";
    private static final AuthPrincipal MAKER = new AuthPrincipal("fe-maker", "REVIEWER", List.of("REVIEWER"));
    private static final AuthPrincipal OTHER = new AuthPrincipal("fe-other", "REVIEWER", List.of("REVIEWER"));
    private static final AuthPrincipal ROOT_MAKER = AuthPrincipal.elevated("fe-maker", "SUPER_ADMIN", List.of("SUPER_ADMIN"));
    private static final AuthPrincipal ROOT_OTHER = AuthPrincipal.elevated("fe-root", "SUPER_ADMIN", List.of("SUPER_ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-pricing-service", "SERVICE", List.of());

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="four-eyes-test" name="Four eyes test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="review" name="Review" flowable:candidateGroups="REVIEWER"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="review"/>
                    <sequenceFlow id="f2" sourceRef="review" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private RepositoryService repository;

    @BeforeEach
    void deploy() {
        repository.createDeployment().addString("four-eyes-test.bpmn20.xml", BPMN).deploy();
    }

    private TaskResponse start(Object fourEyes, String subjectId) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("makerId", "fe-maker");
        if (fourEyes != null) {
            variables.put("fourEyes", fourEyes);
        }
        String instance = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("TEST", subjectId, "http://localhost/none", variables)).instanceId();
        return workflow.findOpenTasksOfInstance(instance).get(0);
    }

    @Test
    void theMakerCannotClaimEvenWhenOfferedTheStep() {
        TaskResponse task = start(true, "claim");
        ForbiddenException denied = assertThrows(ForbiddenException.class, () -> workflow.claimTask(task.taskId(), MAKER));
        assertEquals(MESSAGE, denied.getMessage());
        workflow.claimTask(task.taskId(), OTHER);
    }

    @Test
    void theMakerCannotCompleteTheStep() {
        TaskResponse task = start(true, "complete");
        ForbiddenException denied = assertThrows(ForbiddenException.class,
                () -> workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED")), MAKER));
        assertEquals(MESSAGE, denied.getMessage());
        assertEquals(1, workflow.findOpenTasksOfInstance(task.processInstanceId()).size(), "the step is still open");
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED")), OTHER);
        assertTrue(workflow.findOpenTasksOfInstance(task.processInstanceId()).isEmpty());
    }

    @Test
    void aSuperAdminWhoIsTheMakerIsBarredToo() {
        TaskResponse task = start(true, "root");
        assertEquals(MESSAGE, assertThrows(ForbiddenException.class, () -> workflow.claimTask(task.taskId(), ROOT_MAKER)).getMessage());
        assertEquals(MESSAGE, assertThrows(ForbiddenException.class,
                () -> workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of()), ROOT_MAKER)).getMessage());
        // another super admin keeps the usual "may always act" power
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED")), ROOT_OTHER);
    }

    @Test
    void aBackendServiceIsNotBarred() {
        TaskResponse task = start(true, "service");
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED"), "fe-maker", null), SERVICE);
        assertTrue(workflow.findOpenTasksOfInstance(task.processInstanceId()).isEmpty());
    }

    @Test
    void theStepCannotBeHandedToTheMaker() {
        TaskResponse task = start(true, "reassign");
        workflow.claimTask(task.taskId(), OTHER);
        ForbiddenException denied = assertThrows(ForbiddenException.class, () -> workflow.reassignTask(task.taskId(), "fe-maker", OTHER));
        assertEquals(FourEyesConstants.MAKER_ASSIGN_MESSAGE, denied.getMessage());
        ForbiddenException rootDenied = assertThrows(ForbiddenException.class, () -> workflow.reassignTask(task.taskId(), " fe-maker ", ROOT_OTHER));
        assertEquals(FourEyesConstants.MAKER_ASSIGN_MESSAGE, rootDenied.getMessage());
    }

    @Test
    void theMakerDoesNotSeeTheStepAsActionable() {
        TaskResponse task = start(true, "view");
        assertTrue(workflow.findTasks(KEY, null, TaskView.ACTIONABLE, MAKER).stream().noneMatch(t -> t.taskId().equals(task.taskId())));
        assertTrue(workflow.findTasks(KEY, null, TaskView.ACTIONABLE, ROOT_MAKER).stream().noneMatch(t -> t.taskId().equals(task.taskId())));
        assertTrue(workflow.findTasks(KEY, null, TaskView.ACTIONABLE, OTHER).stream().anyMatch(t -> t.taskId().equals(task.taskId())));
    }

    @Test
    void withoutTheFlagNothingChanges() {
        TaskResponse off = start(false, "off");
        workflow.claimTask(off.taskId(), MAKER);
        TaskResponse absent = start(null, "absent");
        workflow.completeTask(absent.taskId(), new CompleteTaskRequest(Map.of()), MAKER);
        TaskResponse asText = start("true", "text");
        assertThrows(ForbiddenException.class, () -> workflow.claimTask(asText.taskId(), MAKER), "the text \"true\" switches it on too");
    }
}
