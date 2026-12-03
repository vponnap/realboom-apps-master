package com.rider.workflowservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.dto.AttachmentResponse;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.integration.dms.DmsClient;
import com.rider.workflowservice.integration.dms.DmsDocument;
import com.rider.workflowservice.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import org.flowable.engine.TaskService;
import org.flowable.engine.task.Comment;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Files attached to a task. The bytes live in Rider_DMS; the task keeps a record (as a Flowable comment of type
 * {@code attachment}) with the document id, so the history shows who attached what and when. Attaching follows the same
 * rule as commenting: only someone who may act on the task. Downloading is for staff, and only for documents this
 * service filed itself.
 */
@Service
@RequiredArgsConstructor
public class TaskAttachmentService {

    /** DMS category every task attachment is filed under; a download refuses any other. */
    public static final String CATEGORY = "workflow-attachments";
    static final long MAX_BYTES = 10L * 1024 * 1024;

    private final TaskService taskService;
    private final TaskAudit audit;
    private final DmsClient dms;
    private final ObjectMapper objectMapper;
    private final WorkflowService workflow;

    /** A file read back from the store, ready to send. */
    public record Download(byte[] bytes, String contentType, String fileName) {
    }

    public AttachmentResponse add(String taskId, byte[] bytes, String fileName, String contentType, AuthPrincipal rawCaller) {
        if (bytes == null || bytes.length == 0) {
            throw new WorkflowException("The file is empty.");
        }
        if (bytes.length > MAX_BYTES) {
            throw new WorkflowException("The file is larger than 10 MB.");
        }
        Task task = workflow.requireActionableTask(taskId, rawCaller, "You cannot attach a file to a task that is not assigned or offered to you.");
        String name = cleanName(fileName);
        DmsDocument stored = dms.upload(CATEGORY, task.getProcessInstanceId(), bytes, name, rawCaller.userId(), rawCaller.tenantId());
        String author = rawCaller.isService() ? null : rawCaller.userId();
        try {
            audit.attachment(taskId, task.getProcessInstanceId(), author, objectMapper.writeValueAsString(Map.of(
                    "documentId", stored.id(),
                    "fileName", stored.originalFileName() != null ? stored.originalFileName() : name,
                    "contentType", stored.contentType() != null ? stored.contentType() : (contentType == null ? "" : contentType),
                    "sizeBytes", stored.sizeBytes() > 0 ? stored.sizeBytes() : bytes.length)));
        } catch (JsonProcessingException e) {
            throw new WorkflowException("Could not record the attachment.");
        }
        return list(taskId).stream().filter(a -> stored.id().equals(a.documentId())).findFirst().orElseThrow();
    }

    /** The task's attachments; a 404 when the task belongs to an organization the caller cannot reach. */
    public List<AttachmentResponse> list(String taskId, AuthPrincipal caller) {
        workflow.requireTaskVisible(taskId, caller);
        return list(taskId);
    }

    public List<AttachmentResponse> list(String taskId) {
        return taskService.getTaskComments(taskId, TaskAudit.TYPE_ATTACHMENT).stream()
                .sorted(java.util.Comparator.comparing(Comment::getTime))
                .map(this::toResponse)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** The file, if it is one this service attached. */
    public Download download(String documentId, AuthPrincipal caller) {
        if (caller == null || caller.isEndUser()) {
            throw new ForbiddenException("Attachments can only be downloaded by staff accounts.");
        }
        DmsDocument document = dms.metadata(documentId, caller.userId());
        if (!CATEGORY.equals(document.category())) {
            // Never let this endpoint become a way to read other documents (an applicant's licence, say).
            throw new NotFoundException("No task attachment has the id '" + documentId + "'.");
        }
        // The file belongs to a process instance (its owner id); an instance of another organization answers 404, like a missing file.
        try {
            workflow.requireInstanceVisible(document.ownerId(), caller);
        } catch (NotFoundException e) {
            throw new NotFoundException("No task attachment has the id '" + documentId + "'.");
        }
        return new Download(dms.download(document, caller.userId()),
                document.contentType() == null || document.contentType().isBlank() ? "application/octet-stream" : document.contentType(),
                document.originalFileName() == null ? documentId : document.originalFileName());
    }

    /** Reads one attachment comment back; null when it is not valid JSON of the expected shape. */
    AttachmentResponse toResponse(Comment comment) {
        try {
            Map<?, ?> json = objectMapper.readValue(comment.getFullMessage(), Map.class);
            return new AttachmentResponse(String.valueOf(json.get("documentId")), comment.getTaskId(),
                    String.valueOf(json.get("fileName")), String.valueOf(json.get("contentType")),
                    json.get("sizeBytes") instanceof Number n ? n.longValue() : 0L, comment.getUserId(), comment.getTime());
        } catch (Exception e) {
            return null;
        }
    }

    /** A file name safe to store and show: no path, no control characters, a sensible length. */
    static String cleanName(String fileName) {
        String name = fileName == null ? "" : fileName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) {
            return "attachment";
        }
        return name.length() > 150 ? name.substring(name.length() - 150) : name;
    }
}
