package com.rider.workflowservice.allocation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TimelineEntry;
import com.rider.workflowservice.service.InstanceTimelineService;
import com.rider.workflowservice.service.UamUserDirectory;
import com.rider.workflowservice.service.WorkflowService;

/**
 * Allocation on the real engine: a step offered to a UAM role is handed to one person when it opens, by the strategy the
 * settings name for its process. UAM is the only mock. Every test uses its own process key because the round-robin
 * position is kept per process step.
 */
@SpringBootTest
@TestPropertySource(properties = "workflow.allocation.rules=alloc-rr=ROUND_ROBIN,alloc-ll=LEAST_LOADED,alloc-users=ROUND_ROBIN,"
        + "alloc-fixed=ROUND_ROBIN,alloc-down=ROUND_ROBIN,alloc-line=ROUND_ROBIN,alloc-gone=ROUND_ROBIN")
class TaskAllocationIntegrationTest {

    private static final String CALLBACK = "http://owner.test/api/internal/workflow-callback";
    private static final String ROLE = "REVIEWER";
    private final AtomicInteger subjects = new AtomicInteger();

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private RepositoryService repository;
    @Autowired
    private TaskService tasks;
    @Autowired
    private InstanceTimelineService timelines;
    @MockBean
    private UamUserDirectory uam;

    @BeforeEach
    void rolePeople() {
        when(uam.userIdsWithRole(ROLE)).thenReturn(List.of("u3", "u1", "u2"));
    }

    private void deploy(String key, String stepAttributes) {
        String bpmn = """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:flowable="http://flowable.org/bpmn" targetNamespace="http://rider.com/test">
                    <process id="%s" name="%s" isExecutable="true">
                        <startEvent id="s"/>
                        <userTask id="review" name="Review" %s/>
                        <endEvent id="e"/>
                        <sequenceFlow id="f1" sourceRef="s" targetRef="review"/>
                        <sequenceFlow id="f2" sourceRef="review" targetRef="e"/>
                    </process>
                </definitions>
                """.formatted(key, key, stepAttributes);
        repository.createDeployment().addString(key + ".bpmn20.xml", bpmn).deploy();
    }

    private String start(String key) {
        return workflow.startProcessInstance(key,
                new StartProcessInstanceRequest("TEST", "subject-" + subjects.incrementAndGet(), CALLBACK, null)).instanceId();
    }

    private Task openTask(String instanceId) {
        return tasks.createTaskQuery().processInstanceId(instanceId).singleResult();
    }

    private List<String> assigneesOf(String key, int howMany) {
        List<String> assignees = new ArrayList<>();
        for (int i = 0; i < howMany; i++) {
            assignees.add(openTask(start(key)).getAssignee());
        }
        return assignees;
    }

    @Test
    void roundRobinHandsEachNewStepToTheNextPersonInIdOrder() {
        deploy("alloc-rr", "flowable:candidateGroups=\"" + ROLE + "\"");

        assertEquals(List.of("u1", "u2", "u3", "u1", "u2"), assigneesOf("alloc-rr", 5));
    }

    @Test
    void leastLoadedSkipsSomeoneAlreadyHoldingManySteps() {
        // own role and people, so steps left open by other tests do not change the counts
        when(uam.userIdsWithRole("LOAD_ROLE")).thenReturn(List.of("l1", "l2", "l3"));
        deploy("alloc-pool-for-load", "flowable:candidateGroups=\"LOAD_ROLE\"");
        deploy("alloc-ll", "flowable:candidateGroups=\"LOAD_ROLE\"");
        // l1 already holds three open steps (claimed by hand from a pool process)
        for (int i = 0; i < 3; i++) {
            tasks.claim(openTask(start("alloc-pool-for-load")).getId(), "l1");
        }

        assertEquals(List.of("l2", "l3", "l2"), assigneesOf("alloc-ll", 3));
    }

    @Test
    void aProcessNobodyConfiguredStaysAPoolForPeopleToClaim() {
        deploy("alloc-unconfigured", "flowable:candidateGroups=\"" + ROLE + "\"");

        Task task = openTask(start("alloc-unconfigured"));

        assertNull(task.getAssignee());
        assertEquals(1, tasks.createTaskQuery().taskId(task.getId()).taskCandidateGroup(ROLE).count());
    }

    @Test
    void stepsOfferedToNamedUsersAreSharedAmongThem() {
        deploy("alloc-users", "flowable:candidateUsers=\"zed,amy\"");

        assertEquals(List.of("amy", "zed", "amy"), assigneesOf("alloc-users", 3));
    }

    @Test
    void aStepAlreadyAssignedByTheProcessIsLeftAlone() {
        deploy("alloc-fixed", "flowable:assignee=\"boss\"");

        assertEquals("boss", openTask(start("alloc-fixed")).getAssignee());
    }

    @Test
    void whenUamCannotSayWhoIsInTheRoleTheStepStillOpensAndStaysInThePool() {
        deploy("alloc-down", "flowable:candidateGroups=\"" + ROLE + "\"");
        when(uam.userIdsWithRole(anyString())).thenThrow(new DownstreamUnavailableException("uam",
                DownstreamUnavailableException.Reason.TIMEOUT, new RuntimeException("slow")));

        Task task = openTask(start("alloc-down"));

        assertNull(task.getAssignee());
        assertTrue(tasks.createTaskQuery().processInstanceId(task.getProcessInstanceId()).active().count() == 1);
    }

    @Test
    void anEmptyRoleLeavesTheStepInThePool() {
        deploy("alloc-gone", "flowable:candidateGroups=\"NOBODY_HOLDS_THIS\"");
        when(uam.userIdsWithRole("NOBODY_HOLDS_THIS")).thenReturn(List.of());

        assertNull(openTask(start("alloc-gone")).getAssignee());
    }

    @Test
    void theHistoryRecordsThatTheRuleHandedTheStepOverAndToWhom() {
        deploy("alloc-line", "flowable:candidateGroups=\"" + ROLE + "\"");

        String instance = start("alloc-line");

        List<TimelineEntry> allocated = timelines.timeline(instance).entries().stream()
                .filter(entry -> "ALLOCATED".equals(entry.type())).toList();
        assertEquals(1, allocated.size());
        assertEquals(openTask(instance).getAssignee(), allocated.get(0).text());
        assertNull(allocated.get(0).actor(), "a rule did it, not a person");
    }
}
