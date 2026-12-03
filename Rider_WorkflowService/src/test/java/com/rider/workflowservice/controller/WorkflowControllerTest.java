package com.rider.workflowservice.controller;

import com.rider.workflowservice.dto.AddCommentRequest;
import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.ReassignRequest;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.dto.ReturnInstanceRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.service.InstanceTimelineService;
import com.rider.workflowservice.service.TaskAttachmentService;
import com.rider.workflowservice.service.TaskView;
import com.rider.workflowservice.service.WorkflowReportService;
import com.rider.workflowservice.service.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkflowControllerTest {

    private WorkflowService workflow;
    private InstanceTimelineService timeline;
    private WorkflowReportService reports;
    private TaskAttachmentService attachments;
    private WorkflowController controller;
    private final AuthPrincipal person = new AuthPrincipal("u1", "REVIEWER", List.of("REVIEWER"), "rev", false, "org-a");
    private final AuthPrincipal service = new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, List.of());

    @BeforeEach
    void setUp() {
        workflow = Mockito.mock(WorkflowService.class);
        timeline = Mockito.mock(InstanceTimelineService.class);
        reports = Mockito.mock(WorkflowReportService.class);
        attachments = Mockito.mock(TaskAttachmentService.class);
        controller = new WorkflowController(workflow, timeline, reports, attachments);
    }

    @Test
    void healthReportsUp() {
        ResponseEntity<ResponseObject> r = controller.health();

        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("UP", ((Map<?, ?>) r.getBody().getObject()).get("status"));
    }

    @Test
    void aPersonsInstanceBelongsToTheirOwnOrganizationEvenIfTheyNameAnother() {
        StartProcessInstanceRequest request = new StartProcessInstanceRequest("DRIVER", "d1", "http://cb",
                Map.of("organizationId", "org-evil"));

        ResponseEntity<ResponseObject> r = controller.startInstance("proc", person, request);

        assertEquals(HttpStatus.CREATED, r.getStatusCode());
        verify(workflow).startProcessInstance("proc", request, null, "org-a");
    }

    @Test
    void aServiceMayNameTheOrganizationAndNullVariablesAreTolerated() {
        StartProcessInstanceRequest named = new StartProcessInstanceRequest("S", "1", "http://cb", Map.of("organizationId", "org-b"));
        StartProcessInstanceRequest bare = new StartProcessInstanceRequest("S", "2", "http://cb", null);

        controller.startInstance("proc", service, named);
        controller.startInstance("proc", null, bare);

        verify(workflow).startProcessInstance("proc", named, null, "org-b");
        verify(workflow).startProcessInstance("proc", bare, null, null);
    }

    @Test
    void listTasksCapsPageSizeAndReturnsTheTotalHeader() {
        when(workflow.findTaskPage(any(), any(), any(), any(), any(), any(), any())).thenReturn(new WorkflowService.TaskPage(List.of(), 42));

        ResponseEntity<ResponseObject> r = controller.listTasks("p", "T", "mine", 1, 9999, "q", "step", "2026-01-01", "2026-01-31", person);

        assertEquals("42", r.getHeaders().getFirst("X-Total-Count"));
        ArgumentCaptor<Integer> size = ArgumentCaptor.forClass(Integer.class);
        verify(workflow).findTaskPage(eq("p"), eq("T"), eq(TaskView.MINE), eq(person), eq(1), size.capture(), any());
        assertEquals(200, size.getValue());
    }

    @Test
    void listTasksFloorsPageSizeAndLeavesItOutWhenNotGiven() {
        when(workflow.findTaskPage(any(), any(), any(), any(), any(), any(), any())).thenReturn(new WorkflowService.TaskPage(List.of(), 0));

        controller.listTasks(null, null, null, null, 0, null, null, null, null, person);
        controller.listTasks(null, null, "bogus", null, null, null, null, null, null, person);

        verify(workflow).findTaskPage(eq(null), eq(null), eq(TaskView.ALL), eq(person), eq(null), eq(1), any());
        verify(workflow).findTaskPage(eq(null), eq(null), eq(TaskView.ALL), eq(person), eq(null), eq(null), any());
    }

    @Test
    void taskActionsDelegateWithTheCaller() {
        assertEquals(HttpStatus.OK, controller.claimTask("t1", person).getStatusCode());
        assertEquals(HttpStatus.OK, controller.releaseTask("t1", person).getStatusCode());
        assertEquals(HttpStatus.OK, controller.reassignTask("t1", new ReassignRequest("u9"), person).getStatusCode());
        CompleteTaskRequest complete = new CompleteTaskRequest(Map.of("approved", true));
        assertEquals(HttpStatus.OK, controller.completeTask("t1", complete, person).getStatusCode());
        assertEquals(HttpStatus.OK, controller.returnInstance("i1", new ReturnInstanceRequest("bad", "a1"), person).getStatusCode());

        verify(workflow).claimTask("t1", person);
        verify(workflow).releaseTask("t1", person);
        verify(workflow).reassignTask("t1", "u9", person);
        verify(workflow).completeTask("t1", complete, person);
        verify(workflow).returnInstance("i1", "bad", "a1", person);
    }

    @Test
    void commentsAreCheckedForVisibilityBeforeTheyAreListed() {
        assertEquals(HttpStatus.OK, controller.listComments("t1", person).getStatusCode());
        assertEquals(HttpStatus.CREATED, controller.addComment("t1", new AddCommentRequest("hi"), person).getStatusCode());

        verify(workflow).requireTaskVisible("t1", person);
        verify(workflow).commentsOf("t1");
        verify(workflow).addComment("t1", "hi", person);
    }

    @Test
    void attachmentsAreAddedListedAndDownloadedSafely() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a b.pdf", "application/pdf", new byte[]{1, 2});

        assertEquals(HttpStatus.CREATED, controller.addAttachment("t1", file, person).getStatusCode());
        assertEquals(HttpStatus.OK, controller.listAttachments("t1", person).getStatusCode());
        verify(attachments).add("t1", new byte[]{1, 2}, "a b.pdf", "application/pdf", person);
        verify(attachments).list("t1", person);

        when(attachments.download("d1", person)).thenReturn(new TaskAttachmentService.Download(new byte[]{9}, "application/pdf", "a b.pdf"));
        ResponseEntity<byte[]> download = controller.downloadAttachment("d1", person);
        assertArrayEquals(new byte[]{9}, download.getBody());
        assertEquals("nosniff", download.getHeaders().getFirst("X-Content-Type-Options"));
        assertTrue(download.getHeaders().getFirst("Content-Disposition").startsWith("attachment"));
        assertEquals("application/pdf", download.getHeaders().getContentType().toString());
    }

    @Test
    void reportsTimelineAndInstanceLookupsDelegate() {
        when(workflow.findInstanceByReference("DRV-1", person)).thenReturn("inst-1");

        assertEquals(HttpStatus.OK, controller.reportSummary("2026-01-01", null, "p", person).getStatusCode());
        ResponseEntity<ResponseObject> byRef = controller.instanceByReference("DRV-1", person);
        assertEquals("inst-1", ((Map<?, ?>) byRef.getBody().getObject()).get("instanceId"));
        assertEquals(HttpStatus.OK, controller.timeline("i1", person).getStatusCode());
        assertNull(controller.getInstance("i1", person).getBody().getErrorMsg());

        verify(reports).report(any(), any(), eq("p"), eq(person));
        verify(timeline).timeline("i1", person);
        verify(workflow).getInstance("i1", person);
    }
}
