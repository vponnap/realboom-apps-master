package com.railcab.config.qa.adapter.in.web;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.qa.adapter.in.web.QaDtos.SyncRequest;
import com.railcab.config.qa.application.QaEndpointQuery;
import com.railcab.config.qa.application.QaEndpointService;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The API endpoint inventory: which documented API endpoints the automated API tests call. The catalog is pushed by the
 * publish script on every run; the screen only reads. Platform-wide data. Access is decided by the gateway from the
 * CONFIG_QA_ENDPOINT_* privileges.
 */
@RestController
@RequestMapping("/api/v1/config/qa/endpoints")
@Tag(name = "QA endpoint inventory", description = "Which documented API endpoints the QA tests call, and how often.")
public class QaEndpointController {

    private static final String CSV_NAME = "qa-endpoints.csv";

    private final QaEndpointService service;
    private final ObjectMapper mapper;

    public QaEndpointController(QaEndpointService service, ObjectMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @Operation(summary = "Sync the privilege catalog",
            description = "Idempotent upsert of the whole gateway catalog (at most 5000 entries, 2 MB). An entry that is no longer "
                    + "in the catalog becomes undocumented; rows are never deleted, so the call history stays.")
    @PostMapping(value = "/sync", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> sync(@RequestBody String body) {
        CurrentUser.requireId();
        SyncRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_RUN_BODY_BYTES, SyncRequest.class);
        List<com.railcab.config.qa.domain.QaCatalogEntry> entries = request.entries() == null ? null
                : request.entries().stream().map(e -> e == null ? null : e.toEntry()).toList();
        return ResponseEntity.ok(CommonResponseObject.success(service.sync(request.source(), entries)));
    }

    @Operation(summary = "List endpoints",
            description = "The inventory table with the overall coverage. tested=true means called at least once. Size is capped at 50.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String module,
                                                     @RequestParam(required = false) String subModule,
                                                     @RequestParam(required = false) String method,
                                                     @RequestParam(required = false) String tested,
                                                     @RequestParam(required = false) String documented,
                                                     @RequestParam(required = false) String q,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(required = false) Integer size) {
        QaEndpointFilter filter = QaEndpointQuery.of(module, subModule, method, tested, documented, q);
        return ResponseEntity.ok(CommonResponseObject.success(
                service.search(filter, page, size == null ? QaConstants.DEFAULT_PAGE_SIZE : size)));
    }

    @Operation(summary = "Export endpoints", description = "The filtered inventory as CSV, at most 5000 rows.")
    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<String> export(@RequestParam(required = false) String module,
                                         @RequestParam(required = false) String subModule,
                                         @RequestParam(required = false) String method,
                                         @RequestParam(required = false) String tested,
                                         @RequestParam(required = false) String documented,
                                         @RequestParam(required = false) String q) {
        QaEndpointFilter filter = QaEndpointQuery.of(module, subModule, method, tested, documented, q);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + CSV_NAME + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(QaCsvWriter.endpoints(service.exportRows(filter)));
    }

    @Operation(summary = "Filter choices", description = "Modules with their sub-modules, and the methods in use.")
    @GetMapping("/filters")
    public ResponseEntity<CommonResponseObject> filters() {
        return ResponseEntity.ok(CommonResponseObject.success(service.filters()));
    }

    @Operation(summary = "Get one endpoint", description = "The endpoint with the test cases that called it.")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(CommonResponseObject.success(service.get(id)));
    }
}
