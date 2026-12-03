package com.railcab.config.qa.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.qa.adapter.in.web.QaDtos.RunTestSetRequest;
import com.railcab.config.qa.adapter.in.web.QaDtos.TestSetRequest;
import com.railcab.config.qa.adapter.in.web.QaDtos.TestSetResponse;
import com.railcab.config.qa.application.QaTestSetService;
import com.railcab.config.qa.application.QaTestSetService.Draft;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Test sets (named groups of tests picked by a tag expression) and starting a run of one. Platform-wide data. Access is
 * decided by the gateway from the CONFIG_QA_TEST_SET_* privileges. Bodies are the documents themselves.
 */
@RestController
@RequestMapping("/api/v1/config/qa/test-sets")
@Tag(name = "QA test sets", description = "Manage QA test sets and run them from the portal.")
public class QaTestSetController {

    private final QaTestSetService service;
    private final ObjectMapper mapper;

    public QaTestSetController(QaTestSetService service, ObjectMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @Operation(summary = "List test sets", description = "By name, at most 200.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list() {
        return ResponseEntity.ok(CommonResponseObject.success(service.list().stream().map(TestSetResponse::of).toList()));
    }

    @Operation(summary = "Get one test set")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(CommonResponseObject.success(TestSetResponse.of(service.get(id))));
    }

    @Operation(summary = "Create a test set", description = "The name must be unique; the tag expression is checked.")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> create(@RequestBody String body) {
        String userId = CurrentUser.requireId();
        TestSetRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_DOCUMENT_BODY_BYTES, TestSetRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(TestSetResponse.of(service.create(draft(request), userId))));
    }

    @Operation(summary = "Change a test set", description = "Send the version you loaded; 409 when someone else changed it.")
    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> update(@PathVariable String id, @RequestBody String body) {
        CurrentUser.requireId();
        TestSetRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_DOCUMENT_BODY_BYTES, TestSetRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(TestSetResponse.of(service.update(id, draft(request)))));
    }

    @Operation(summary = "Delete a test set")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.ok(CommonResponseObject.success("QA test set deleted", null));
    }

    @Operation(summary = "Run a test set in Jenkins",
            description = "Starts the set's tag expression in a non-production environment. Answers 202; 503 when starting "
                    + "runs is switched off or Jenkins is down.")
    @PostMapping(value = "/{id}/run", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> run(@PathVariable String id, @RequestBody String body) {
        String userId = CurrentUser.requireId();
        RunTestSetRequest request = QaRequestParser.parse(mapper, body, QaConstants.MAX_DOCUMENT_BODY_BYTES, RunTestSetRequest.class);
        return ResponseEntity.accepted().body(CommonResponseObject.success(service.run(id, request.environment(), userId)));
    }

    private static Draft draft(TestSetRequest r) {
        return new Draft(r.name(), r.workspace(), r.suite(), r.tagExpression(), r.description(), r.version());
    }
}
