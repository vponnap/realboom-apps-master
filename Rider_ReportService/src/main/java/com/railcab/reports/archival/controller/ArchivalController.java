package com.railcab.reports.archival.controller;

import com.railcab.reports.archival.config.ArchivalProperties;
import com.railcab.reports.archival.dto.ArchivalCorrectionHistoryRequest;
import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalCorrectionResponse;
import com.railcab.reports.archival.dto.ArchivalRetrieveRequest;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.model.ArchivalExecutionResult;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.archival.service.MongoArchivalService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;
import com.railcab.reports.util.security.SecurityContextUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Archival is optional (archival.enabled, off by default) -- don't register these endpoints at
// all when it's off, so a disabled deployment returns a clean 404 instead of a 500 from deep in
// the service layer.
@RestController
@RequestMapping(ReportsConstants.API_REPORTS_V1 + "/archival")
@ConditionalOnProperty(prefix = "archival", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class ArchivalController {

    private final MongoArchivalService mongoArchivalService;
    private final ArchivalRetrievalService archivalRetrievalService;
    private final ArchivalCorrectionService archivalCorrectionService;
    private final ArchivalSearchService archivalSearchService;
    private final ArchivalProperties archivalProperties;

    // Manual trigger for the same workflow used by scheduler.
    @PostMapping("/run")
    public ResponseEntity<CommonResponseObject> runArchivalNow() {
        ArchivalExecutionResult result = mongoArchivalService.runArchivalNow();
        return ApiResponseHelper.ok("Archival run completed", result);
    }

    // Tier-aware read-only retrieval endpoint (no HOT restore).
    @PostMapping("/retrieve")
    public ResponseEntity<CommonResponseObject> retrieve(@RequestBody CommonRequestObject request) {
        ArchivalRetrieveRequest payload = RequestMapperUtil.map(request, ArchivalRetrieveRequest.class);

        if (payload.getCollectionName() == null || payload.getCollectionName().isBlank()) {
            throw new IllegalArgumentException("collectionName is required");
        }
        if (payload.getId() == null || payload.getId().isBlank()) {
            throw new IllegalArgumentException("id is required");
        }

        ArchivalRetrieveResponse response = archivalRetrievalService.retrieveById(
                payload.getCollectionName(),
                payload.getId()
        );
        return ApiResponseHelper.ok("Archival retrieval completed", response);
    }

    // Exposes effective archival policy for validation/ops visibility.
    @PostMapping("/policy")
    public ResponseEntity<CommonResponseObject> getPolicy() {
        return ApiResponseHelper.ok("Archival policy", archivalProperties);
    }

    @PostMapping("/search")
    public ResponseEntity<CommonResponseObject> search(@RequestBody CommonRequestObject request) {
        ArchivalSearchRequest payload = RequestMapperUtil.map(request, ArchivalSearchRequest.class);
        ArchivalSearchResponse response = archivalSearchService.search(payload);
        return ApiResponseHelper.ok("Archival search completed", response);
    }

    @PostMapping("/corrections/create")
    public ResponseEntity<CommonResponseObject> createCorrection(@RequestBody CommonRequestObject request) {
        ArchivalCorrectionRequest payload = RequestMapperUtil.map(request, ArchivalCorrectionRequest.class);
        String correctedBy = resolveActor();
        ArchivalCorrectionResponse response = archivalCorrectionService.createCorrection(payload, correctedBy);
        return ApiResponseHelper.ok("Archival correction created", response);
    }

    @PostMapping("/corrections/history")
    public ResponseEntity<CommonResponseObject> getCorrectionHistory(@RequestBody CommonRequestObject request) {
        ArchivalCorrectionHistoryRequest payload = RequestMapperUtil.map(request, ArchivalCorrectionHistoryRequest.class);

        if (payload.getCollectionName() == null || payload.getCollectionName().isBlank()) {
            throw new IllegalArgumentException("collectionName is required");
        }
        if (payload.getId() == null || payload.getId().isBlank()) {
            throw new IllegalArgumentException("id is required");
        }

        return ApiResponseHelper.ok(
                "Archival correction history",
                archivalCorrectionService.getCorrectionHistory(payload.getCollectionName(), payload.getId())
        );
    }

    private String resolveActor() {
        return SecurityContextUtil.currentUserIdOrDefault(ReportsConstants.ACTOR_SYSTEM);
    }
}
