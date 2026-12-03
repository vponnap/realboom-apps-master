package com.railcab.config.qa.adapter.in.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.PageResult;
import com.railcab.config.qa.adapter.in.web.QaDtos.CreateRunRequest;
import com.railcab.config.qa.adapter.in.web.QaDtos.DocumentInfoResponse;
import com.railcab.config.qa.adapter.in.web.QaDtos.DocumentRequest;
import com.railcab.config.qa.adapter.in.web.QaDtos.DocumentResponse;
import com.railcab.config.qa.adapter.in.web.QaDtos.RunDetailResponse;
import com.railcab.config.qa.adapter.in.web.QaDtos.RunSummaryResponse;
import com.railcab.config.qa.adapter.in.web.QaDtos.TriggerRequest;
import com.railcab.config.qa.application.QaPage;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.application.QaTestSetService;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * QA automation: runs uploaded by Jenkins, starting a run from the portal, and the QA documents (plan, pilot script).
 * Bodies are the documents themselves (not wrapped in a requestObject). Data is platform-wide (no tenant). Access is
 * decided by the gateway from the CONFIG_QA_RUN_* and CONFIG_QA_DOCUMENT_* privileges.
 */
@RestController
@RequestMapping("/api/v1/config/qa")
@Tag(name = "QA automation", description = "Upload and read QA automation runs and QA documents; start a run.")
public class QaController {

    private final QaService service;
    private final QaTestSetService testSets;
    private final ObjectMapper mapper;

    public QaController(QaService service, QaTestSetService testSets, ObjectMapper mapper) {
        this.service = service;
        this.testSets = testSets;
        this.mapper = mapper;
    }

    @Operation(summary = "Upload a QA run",
            description = "Idempotent on environment + jenkinsJob + jenkinsBuildNumber + workspace: a repeat replaces the run. "
                    + "Counts and status are computed by the server; a missing release is derived. Body at most about 2 MB, "
                    + "5000 scenarios.")
    @PostMapping(value = "/runs", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> createRun(@RequestBody String body) {
        CurrentUser.requireId();
        CreateRunRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_RUN_BODY_BYTES, CreateRunRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(RunSummaryResponse.of(service.record(request.toCommand()))));
    }

    @Operation(summary = "List QA runs", description = "Newest first, summaries only; size is capped at 50.")
    @GetMapping("/runs")
    public ResponseEntity<CommonResponseObject> listRuns(@RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(required = false) Integer size,
                                                         @RequestParam(required = false) String environment,
                                                         @RequestParam(required = false) String workspace,
                                                         @RequestParam(required = false) String suite,
                                                         @RequestParam(required = false) String release) {
        QaRunFilter filter = new QaRunFilter(blankToNull(environment), blankToNull(workspace), blankToNull(suite),
                blankToNull(release), null, null);
        QaPage result = service.list(filter, page, size == null ? QaConstants.DEFAULT_PAGE_SIZE : size);
        List<RunSummaryResponse> content = result.items().stream().map(RunSummaryResponse::of).toList();
        int totalPages = (int) Math.ceil(result.totalElements() / (double) result.size());
        PageResult<RunSummaryResponse> body = new PageResult<>(content, result.totalElements(), totalPages,
                result.size(), result.page(), content.size(), result.page() == 0, result.page() >= totalPages - 1,
                content.isEmpty());
        return ResponseEntity.ok(CommonResponseObject.success(body));
    }

    @Operation(summary = "Get one QA run", description = "The summary fields plus the scenarios.")
    @GetMapping("/runs/{runId}")
    public ResponseEntity<CommonResponseObject> getRun(@PathVariable String runId) {
        return ResponseEntity.ok(CommonResponseObject.success(RunDetailResponse.of(service.get(runId))));
    }

    @Operation(summary = "Start a QA run in Jenkins",
            description = "Starts a run of a tag expression in a non-production environment. The release name is chosen "
                    + "here and passed to the build. Answers 202; 503 when starting runs is switched off or Jenkins is down.")
    @PostMapping(value = "/runs/trigger", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> trigger(@RequestBody String body) {
        String userId = CurrentUser.requireId();
        TriggerRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_DOCUMENT_BODY_BYTES, TriggerRequest.class);
        return ResponseEntity.accepted().body(CommonResponseObject.success(testSets.trigger(request.workspace(),
                request.suite(), request.environment(), request.tagExpression(), userId)));
    }

    @Operation(summary = "List QA documents",
            description = "Name, title, category, module, updatedAt and sizeBytes; no content. category=QA or API filters the list.")
    @GetMapping("/documents")
    public ResponseEntity<CommonResponseObject> listDocuments(@RequestParam(required = false) String category) {
        return ResponseEntity.ok(CommonResponseObject.success(
                service.listDocuments(category).stream().map(DocumentInfoResponse::of).toList()));
    }

    @Operation(summary = "Get one QA document", description = "The markdown content of a document.")
    @GetMapping("/documents/{name}")
    public ResponseEntity<CommonResponseObject> getDocument(@PathVariable String name) {
        return ResponseEntity.ok(CommonResponseObject.success(DocumentResponse.of(service.getDocument(name))));
    }

    @Operation(summary = "Create or replace a QA document",
            description = "name is a-z 0-9 - (1 to 64 characters); markdown is capped at 512 KB. category is QA (default) or API; an API "
                    + "document needs a module and is named api-<module>.")
    @PostMapping(value = "/documents", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> saveDocument(@RequestBody String body) {
        CurrentUser.requireId();
        DocumentRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_DOCUMENT_BODY_BYTES, DocumentRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(DocumentResponse.of(
                service.saveDocument(request.name(), request.title(), request.markdown(), request.category(), request.module()))));
    }

    @Operation(summary = "Delete a QA document", description = "404 when there is no such document.")
    @DeleteMapping("/documents/{name}")
    public ResponseEntity<CommonResponseObject> deleteDocument(@PathVariable String name) {
        service.deleteDocument(name);
        return ResponseEntity.ok(CommonResponseObject.success("QA document deleted", null));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
