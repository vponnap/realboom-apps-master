package com.railcab.config.coverage.adapter.in.web;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.PageResult;
import com.railcab.config.coverage.adapter.in.web.CoverageDtos.RunDetailResponse;
import com.railcab.config.coverage.adapter.in.web.CoverageDtos.RunSummaryResponse;
import com.railcab.config.coverage.adapter.in.web.CoverageDtos.UploadResponse;
import com.railcab.config.coverage.application.CoveragePage;
import com.railcab.config.coverage.application.CoverageRunService;
import com.railcab.config.coverage.domain.CoverageConstants;
import com.railcab.config.coverage.domain.CoverageValidationException;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Code-coverage runs produced by {@code scripts/collect-coverage.mjs}. The body of the upload is the collector
 * document itself (not wrapped in a requestObject). Data is platform-wide (no tenant). Access is decided by the
 * gateway from the CONFIG_COVERAGE_RUN_* privileges.
 */
@RestController
@RequestMapping("/api/v1/config/coverage")
@Tag(name = "Code coverage", description = "Upload and read code-coverage runs.")
public class CoverageController {

    private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {
    };

    private final CoverageRunService runs;
    private final ObjectMapper mapper;

    public CoverageController(CoverageRunService runs, ObjectMapper mapper) {
        this.runs = runs;
        this.mapper = mapper;
    }

    @Operation(summary = "Upload a coverage run",
            description = "Body is the collector document (schemaVersion 1, at most about 2 MB). The uploader is the caller.")
    @PostMapping(value = "/runs", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> upload(@RequestBody String body) {
        String uploadedBy = CurrentUser.requireId();
        if (body.length() > CoverageConstants.MAX_BODY_BYTES
                || body.getBytes(StandardCharsets.UTF_8).length > CoverageConstants.MAX_BODY_BYTES) {
            throw new CoverageValidationException(List.of("body: larger than " + CoverageConstants.MAX_BODY_BYTES + " bytes"));
        }
        Map<String, Object> document;
        try {
            document = mapper.readValue(body, OBJECT);
        } catch (JsonProcessingException | RuntimeException ex) {
            throw new CoverageValidationException(List.of("body: must be a JSON object"));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(UploadResponse.of(runs.upload(document, uploadedBy))));
    }

    @Operation(summary = "List coverage runs", description = "Newest first, summaries only; size is capped at 50.")
    @GetMapping("/runs")
    public ResponseEntity<CommonResponseObject> list(@RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(required = false) Integer size) {
        CoveragePage result = runs.list(page, size == null ? CoverageConstants.DEFAULT_PAGE_SIZE : size);
        List<RunSummaryResponse> content = result.items().stream().map(RunSummaryResponse::of).toList();
        int totalPages = (int) Math.ceil(result.totalElements() / (double) result.size());
        PageResult<RunSummaryResponse> body = new PageResult<>(content, result.totalElements(), totalPages,
                result.size(), result.page(), content.size(), result.page() == 0, result.page() >= totalPages - 1,
                content.isEmpty());
        return ResponseEntity.ok(CommonResponseObject.success(body));
    }

    @Operation(summary = "Get one coverage run", description = "The full document plus the summary fields.")
    @GetMapping("/runs/{runId}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String runId) {
        return ResponseEntity.ok(CommonResponseObject.success(RunDetailResponse.of(runs.get(runId))));
    }
}
