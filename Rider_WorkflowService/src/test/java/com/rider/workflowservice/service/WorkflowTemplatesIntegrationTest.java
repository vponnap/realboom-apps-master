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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The templates Rider_Web offers for a new workflow (src/test/resources/templates/*.bpmn20.xml, generated from
 * workflow-templates.ts) must pass the service's own checks and run as described. If a template changes in Rider_Web,
 * regenerate these files.
 */
@SpringBootTest
class WorkflowTemplatesIntegrationTest {

    private static final AuthPrincipal ROOT = AuthPrincipal.elevated("root", "ADMIN", List.of("SUPER_ADMIN"));

    @Autowired
    private ProcessDefinitionService definitions;
    @Autowired
    private WorkflowService workflow;
    @Autowired
    private InstanceTimelineService timelines;
    @MockBean
    private UamUserDirectory directory;

    private String template(String id) throws IOException {
        try (var in = getClass().getResourceAsStream("/templates/" + id + ".bpmn20.xml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String start(String key, Map<String, Object> variables) {
        return workflow.startProcessInstance(key, new StartProcessInstanceRequest("T", "x", "http://localhost/none", variables)).instanceId();
    }

    private List<TaskResponse> open(String key, String instance) {
        return workflow.findTasks(key, null, TaskView.ALL, ROOT).stream().filter(t -> t.processInstanceId().equals(instance)).toList();
    }

    private void decide(TaskResponse task, String decision) {
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", decision)), ROOT);
    }

    @Test
    void everyTemplatePassesTheServicesChecksAndDeploys() throws IOException {
        for (String id : List.of("single", "twoStep", "parallel", "quorum", "byAnswer")) {
            DefinitionValidationResult check = definitions.validate(template(id));
            assertTrue(check.valid(), () -> id + ": " + String.join(" | ", check.errors()));
            assertEquals("tpl-" + id.toLowerCase(), definitions.deploy(template(id), "admin", "template " + id).key());
        }
    }

    @Test
    void theSingleAndTwoStepTemplatesApproveAndRejectLikeTheBundledFlows() throws IOException {
        definitions.deploy(template("single"), "admin", "t");
        String approved = start("tpl-single", null);
        decide(open("tpl-single", approved).get(0), "APPROVED");
        assertEquals("APPROVED", timelines.timeline(approved).outcome());
        String rejected = start("tpl-single", null);
        decide(open("tpl-single", rejected).get(0), "REJECTED");
        assertEquals("REJECTED", timelines.timeline(rejected).outcome());

        definitions.deploy(template("twoStep"), "admin", "t");
        String two = start("tpl-twostep", null);
        decide(open("tpl-twostep", two).get(0), "APPROVED");
        assertEquals("Final approval", open("tpl-twostep", two).get(0).taskName());
        decide(open("tpl-twostep", two).get(0), "APPROVED");
        assertEquals("APPROVED", timelines.timeline(two).outcome());
    }

    @Test
    void theParallelTemplateNeedsBothToApprove() throws IOException {
        definitions.deploy(template("parallel"), "admin", "t");

        String both = start("tpl-parallel", null);
        List<TaskResponse> pair = open("tpl-parallel", both);
        assertEquals(2, pair.size());
        pair.forEach(t -> decide(t, "APPROVED"));
        assertEquals("APPROVED", timelines.timeline(both).outcome());

        String one = start("tpl-parallel", null);
        List<TaskResponse> two = open("tpl-parallel", one);
        decide(two.stream().filter(t -> "legalCheck".equals(t.taskKey())).findFirst().orElseThrow(), "REJECTED");
        decide(two.stream().filter(t -> "financeCheck".equals(t.taskKey())).findFirst().orElseThrow(), "APPROVED");
        assertEquals("REJECTED", timelines.timeline(one).outcome());
    }

    private void quorumRun(String key, String one, String two, String three, String expected) {
        String instance = start(key, null);
        List<TaskResponse> reviewers = open(key, instance);
        assertEquals(3, reviewers.size());
        decide(reviewers.stream().filter(t -> "reviewerOne".equals(t.taskKey())).findFirst().orElseThrow(), one);
        decide(reviewers.stream().filter(t -> "reviewerTwo".equals(t.taskKey())).findFirst().orElseThrow(), two);
        // Not decided until the third has too.
        assertTrue(timelines.timeline(instance).active());
        decide(reviewers.stream().filter(t -> "reviewerThree".equals(t.taskKey())).findFirst().orElseThrow(), three);
        assertEquals(expected, timelines.timeline(instance).outcome());
    }

    @Test
    void theQuorumTemplateApprovesWhenAtLeastTwoOfThreeApprove() throws IOException {
        definitions.deploy(template("quorum"), "admin", "t");

        quorumRun("tpl-quorum", "APPROVED", "APPROVED", "APPROVED", "APPROVED");
        quorumRun("tpl-quorum", "APPROVED", "APPROVED", "REJECTED", "APPROVED");
        quorumRun("tpl-quorum", "REJECTED", "APPROVED", "APPROVED", "APPROVED");
        quorumRun("tpl-quorum", "APPROVED", "REJECTED", "REJECTED", "REJECTED");
        quorumRun("tpl-quorum", "REJECTED", "REJECTED", "APPROVED", "REJECTED");
        quorumRun("tpl-quorum", "REJECTED", "REJECTED", "REJECTED", "REJECTED");
    }

    @Test
    void theByAnswerTemplateAddsAnInspectionOnlyWhereTheAnswersSayso() throws IOException {
        definitions.deploy(template("byAnswer"), "admin", "t");

        String suv = start("tpl-byanswer", Map.of("answer_vehicleType", "SUV", "answer_seats", 5));
        assertEquals("Vehicle inspection", open("tpl-byanswer", suv).get(0).taskName());
        decide(open("tpl-byanswer", suv).get(0), "APPROVED");
        assertEquals("Final review", open("tpl-byanswer", suv).get(0).taskName());

        String sedan = start("tpl-byanswer", Map.of("answer_vehicleType", "SEDAN", "answer_seats", 4));
        assertEquals("Final review", open("tpl-byanswer", sedan).get(0).taskName());
    }
}
