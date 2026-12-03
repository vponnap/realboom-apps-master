package com.rider.workflowservice.allocation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.service.UamUserDirectory;
import com.rider.workflowservice.service.WorkflowService;

/** The bundled matrimony-profile-review process: allocated to a moderator, decided, and the decision is queued for the owner. */
@SpringBootTest
@TestPropertySource(properties = "workflow.allocation.rules=matrimony-profile-review=ROUND_ROBIN,matrimony-photo-verification=ROUND_ROBIN,matrimony-rm-case=ROUND_ROBIN")
class ProfileReviewProcessTest {

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private TaskService tasks;
    @Autowired
    private JdbcTemplate jdbc;
    @MockBean
    private UamUserDirectory uam;

    @Test
    void aSubmittedProfileIsAllocatedToAModeratorAndTheirDecisionIsQueuedWithWhoDecided() {
        when(uam.userIdsWithRole("MATRIMONY_MODERATOR")).thenReturn(List.of("mod-b", "mod-a"));

        String instance = workflow.startProcessInstance("matrimony-profile-review",
                new StartProcessInstanceRequest("PROFILE_REVIEW", "profile-42", "http://matrimony.test/api/v1/internal/workflow/callback", null)).instanceId();

        Task task = tasks.createTaskQuery().processInstanceId(instance).singleResult();
        assertNotNull(task.getAssignee(), "round robin hands the ticket to one moderator");

        workflow.completeTask(task.getId(), new CompleteTaskRequest(Map.of("decision", "APPROVED", "reason", "ok"), null, null),
                new com.rider.workflowservice.security.AuthPrincipal(task.getAssignee(), "USER", List.of("MATRIMONY_MODERATOR")));

        String payload = jdbc.queryForObject("SELECT payload_json FROM workflow_callbacks WHERE instance_id = ?", String.class, instance);
        assertEquals(true, payload.contains("\"decision\":\"APPROVED\"") && payload.contains("\"decidedBy\":\"" + task.getAssignee() + "\""), payload);
    }

    @Test
    void thePhotoVerificationProcessIsDeployedAndAllocatedToo() {
        when(uam.userIdsWithRole("MATRIMONY_MODERATOR")).thenReturn(List.of("mod-a"));

        String instance = workflow.startProcessInstance("matrimony-photo-verification",
                new StartProcessInstanceRequest("PHOTO_VERIFICATION", "photo-1", "http://matrimony.test/cb", null)).instanceId();

        assertEquals("mod-a", tasks.createTaskQuery().processInstanceId(instance).singleResult().getAssignee());
    }

    @Test
    void anRmCaseTellsTheOwnerWhoTheCaseWasAllocatedTo() {
        when(uam.userIdsWithRole("MATRIMONY_RM")).thenReturn(List.of("rm-1"));

        String instance = workflow.startProcessInstance("matrimony-rm-case",
                new StartProcessInstanceRequest("RM_CASE", "profile-7", "http://matrimony.test/cb", null)).instanceId();

        String payload = jdbc.queryForObject("SELECT payload_json FROM workflow_callbacks WHERE instance_id = ?", String.class, instance);
        assertEquals(true, payload.contains("\"decision\":\"ALLOCATED\"") && payload.contains("\"allocatedTo\":\"rm-1\""), payload);
    }
}
