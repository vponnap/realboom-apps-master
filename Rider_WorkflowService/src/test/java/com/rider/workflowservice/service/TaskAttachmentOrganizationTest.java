package com.rider.workflowservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.integration.dms.DmsClient;
import com.rider.workflowservice.integration.dms.DmsDocument;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.engine.TaskService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A task attachment of one organization cannot be downloaded by staff of another, even with its document id. */
class TaskAttachmentOrganizationTest {
    private static final AuthPrincipal ORG_B_STAFF = new AuthPrincipal("b", "ADMIN", List.of("ADMIN"), null, false, "org-b");

    @Test
    void anAttachmentOfAnotherOrganizationsInstanceIsNotFoundAndNeverFetched() {
        DmsClient dms = mock(DmsClient.class);
        WorkflowService workflow = mock(WorkflowService.class);
        DmsDocument document = new DmsDocument("doc-1", TaskAttachmentService.CATEGORY, "instance-of-org-a", "x.png", "s.png", "image/png", 3, "CLEAN");
        when(dms.metadata("doc-1", "b")).thenReturn(document);
        doThrow(new NotFoundException("Process instance not found")).when(workflow).requireInstanceVisible("instance-of-org-a", ORG_B_STAFF);
        TaskAttachmentService attachments = new TaskAttachmentService(mock(TaskService.class), null, dms, new ObjectMapper(), workflow);

        assertThrows(NotFoundException.class, () -> attachments.download("doc-1", ORG_B_STAFF));
        verify(dms, never()).download(any(), any());
    }
}
