package com.railcab.config.qa.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.qa.adapter.in.web.QaStudioDtos.EnabledRequest;
import com.railcab.config.qa.adapter.in.web.QaStudioDtos.StudioCaseItem;
import com.railcab.config.qa.adapter.in.web.QaStudioDtos.StudioCaseRequest;
import com.railcab.config.qa.adapter.in.web.QaStudioDtos.StudioCaseResponse;
import com.railcab.config.qa.adapter.in.web.QaStudioDtos.StudioPageResponse;
import com.railcab.config.qa.application.QaStudioCaseService;
import com.railcab.config.qa.application.QaStudioCaseService.StudioPage;
import com.railcab.config.qa.application.QaStudioQuery;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Test Case Studio: single-request API test cases written in the portal, pulled by the Jenkins QA job. Platform-wide data.
 * Access is decided by the gateway from the CONFIG_QA_STUDIO_CASE_* privileges. Bodies are the documents themselves.
 */
@RestController
@RequestMapping("/api/v1/config/qa/studio/cases")
@Tag(name = "QA test case studio", description = "Write, switch and export API test cases for the QA runner.")
public class QaStudioCaseController {

    private final QaStudioCaseService service;
    private final ObjectMapper mapper;

    public QaStudioCaseController(QaStudioCaseService service, ObjectMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @Operation(summary = "List studio cases",
            description = "By case number; each item has no body or assertions but an assertionCount. Size is capped at 50.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String module,
                                                     @RequestParam(required = false) String subModule,
                                                     @RequestParam(required = false) String suite,
                                                     @RequestParam(required = false) String enabled,
                                                     @RequestParam(required = false) String q,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(required = false) Integer size) {
        StudioPage result = service.list(QaStudioQuery.of(module, subModule, suite, enabled, q), page,
                size == null ? QaConstants.DEFAULT_PAGE_SIZE : size);
        return ResponseEntity.ok(CommonResponseObject.success(new StudioPageResponse(
                result.items().stream().map(StudioCaseItem::of).toList(), result.page(), result.size(), result.totalElements(),
                result.totalPages())));
    }

    @Operation(summary = "Export the enabled cases",
            description = "Every enabled case with its body and assertions, by case number, at most 2000, for the Jenkins runner.")
    @GetMapping("/export")
    public ResponseEntity<CommonResponseObject> export() {
        return ResponseEntity.ok(CommonResponseObject.success(
                service.exportEnabled().stream().map(StudioCaseResponse::of).toList()));
    }

    @Operation(summary = "Get one studio case")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(CommonResponseObject.success(StudioCaseResponse.of(service.get(id))));
    }

    @Operation(summary = "Create a studio case",
            description = "The server gives the case its number (ROU_ST_001, ...). The request is checked like the runner will "
                    + "check it: path under /api/, no credentials, a STATUS assertion.")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> create(@RequestBody String body) {
        String userId = CurrentUser.requireId();
        StudioCaseRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_STUDIO_REQUEST_BYTES, StudioCaseRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(StudioCaseResponse.of(service.create(request.toDraft(), userId))));
    }

    @Operation(summary = "Replace a studio case", description = "Send the version you loaded; 409 when someone else changed it.")
    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> update(@PathVariable String id, @RequestBody String body) {
        String userId = CurrentUser.requireId();
        StudioCaseRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_STUDIO_REQUEST_BYTES, StudioCaseRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(StudioCaseResponse.of(service.update(id, request.toDraft(), userId))));
    }

    @Operation(summary = "Switch a studio case on or off", description = "Body: {\"enabled\": true}.")
    @PatchMapping(value = "/{id}/enabled", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> setEnabled(@PathVariable String id, @RequestBody String body) {
        String userId = CurrentUser.requireId();
        EnabledRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_DOCUMENT_BODY_BYTES, EnabledRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(StudioCaseResponse.of(service.setEnabled(id, request.enabled(), userId))));
    }

    @Operation(summary = "Delete a studio case", description = "The case number is never given out again.")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@PathVariable String id) {
        service.delete(id, CurrentUser.requireId());
        return ResponseEntity.ok(CommonResponseObject.success("QA studio case deleted", null));
    }
}
