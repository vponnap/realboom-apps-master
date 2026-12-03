package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.AttachmentResponse;
import com.rider.workflowservice.dto.InstanceTimeline;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.integration.dms.DmsClient;
import com.rider.workflowservice.integration.dms.DmsDocument;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A reviewer attaches a file to a task: it is filed in the document store, recorded on the task, and shown in the history. */
@SpringBootTest
class TaskAttachmentIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String KEY = "attach-test";
    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal BOB = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal DRIVER = new AuthPrincipal("applicant", "DRIVER", List.of("DRIVER"));

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="attach-test" name="Attach test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="t" name="Check" flowable:candidateUsers="alice"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                    <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private TaskAttachmentService attachments;
    @Autowired
    private InstanceTimelineService timelines;
    @Autowired
    private RepositoryService repository;
    @MockBean
    private DmsClient dms;

    private TaskResponse openTask(String instance) {
        return workflow.findTasks(KEY, null, TaskView.ALL, ALICE).stream().filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
    }

    private String start() {
        repository.createDeployment().addString("attach-test.bpmn20.xml", BPMN).deploy();
        return workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "x", "http://localhost/none", null)).instanceId();
    }

    @Test
    void aFileIsFiledInTheDocumentStoreRecordedOnTheTaskAndShownInTheHistory() {
        String instance = start();
        TaskResponse task = openTask(instance);
        byte[] bytes = "licence copy".getBytes();
        when(dms.upload(eq(TaskAttachmentService.CATEGORY), eq(instance), any(), eq("licence.pdf"), eq("alice"), any()))
                .thenReturn(new DmsDocument("doc-1", TaskAttachmentService.CATEGORY, instance, "licence.pdf", "stored-1.pdf", "application/pdf", bytes.length, "CLEAN"));

        AttachmentResponse added = attachments.add(task.taskId(), bytes, "C:\\scans\\licence.pdf", "application/pdf", ALICE);

        assertEquals("doc-1", added.documentId());
        assertEquals("licence.pdf", added.fileName());
        assertEquals("application/pdf", added.contentType());
        assertEquals(bytes.length, added.sizeBytes());
        assertEquals("alice", added.uploadedBy());
        assertEquals(List.of("doc-1"), attachments.list(task.taskId()).stream().map(AttachmentResponse::documentId).toList());

        InstanceTimeline timeline = timelines.timeline(instance);
        assertTrue(timeline.entries().stream().anyMatch(e -> "ATTACHMENT".equals(e.type()) && "licence.pdf".equals(e.text())
                && "doc-1".equals(e.attachmentId()) && "alice".equals(e.actor()) && "Check".equals(e.taskName())));
    }

    @Test
    void onlyThoseWhoMayActOnTheTaskCanAttachAndEmptyOrHugeFilesAreRefused() {
        String instance = start();
        TaskResponse task = openTask(instance);

        assertThrows(ForbiddenException.class, () -> attachments.add(task.taskId(), "x".getBytes(), "a.pdf", "application/pdf", BOB));
        assertThrows(WorkflowException.class, () -> attachments.add(task.taskId(), new byte[0], "a.pdf", "application/pdf", ALICE));
        assertThrows(WorkflowException.class, () -> attachments.add(task.taskId(), new byte[(int) TaskAttachmentService.MAX_BYTES + 1], "a.pdf", "application/pdf", ALICE));
        verify(dms, never()).upload(anyString(), anyString(), any(), anyString(), anyString(), any());
    }

    @Test
    void downloadIsForStaffAndOnlyForFilesThisServiceAttached() {
        DmsDocument ours = new DmsDocument("doc-2", TaskAttachmentService.CATEGORY, "inst", "scan.png", "stored-2.png", "image/png", 3, "CLEAN");
        DmsDocument foreign = new DmsDocument("doc-3", "onboarding", "sub-1", "aadhaar.png", "stored-3.png", "image/png", 3, "CLEAN");
        when(dms.metadata("doc-2", "alice")).thenReturn(ours);
        when(dms.metadata("doc-3", "alice")).thenReturn(foreign);
        when(dms.download(ours, "alice")).thenReturn(new byte[]{1, 2, 3});

        TaskAttachmentService.Download file = attachments.download("doc-2", ALICE);
        assertArrayEquals(new byte[]{1, 2, 3}, file.bytes());
        assertEquals("image/png", file.contentType());
        assertEquals("scan.png", file.fileName());

        // An applicant's own document (or any other) cannot be read through here.
        assertThrows(NotFoundException.class, () -> attachments.download("doc-3", ALICE));
        assertThrows(ForbiddenException.class, () -> attachments.download("doc-2", DRIVER));
    }

    @Test
    void fileNamesAreCleanedOfPathsAndControlCharacters() {
        assertEquals("licence.pdf", TaskAttachmentService.cleanName("C:\\Users\\a\\licence.pdf"));
        assertEquals("licence.pdf", TaskAttachmentService.cleanName("../../etc/licence.pdf"));
        assertEquals("ab.pdf", TaskAttachmentService.cleanName("a\nb.pdf"));
        assertEquals("attachment", TaskAttachmentService.cleanName("   "));
        assertEquals("attachment", TaskAttachmentService.cleanName(null));
        assertEquals(150, TaskAttachmentService.cleanName("x".repeat(400) + ".pdf").length());
    }
}
