package com.railcab.reports.setup.audit.controller;

import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.service.AuditLogService;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ReportsConstants.API_AUDITLOG)
@RequiredArgsConstructor
@Slf4j
public class AuditLogController {

    private  final AuditLogService auditLogService;
    private final ArchivalSearchService archivalSearchService;

    /**
     * Retrieves a audit log by its ID.
     */
    @PostMapping(ReportsConstants.PATH_INQ)
    public ResponseEntity<CommonResponseObject> getById(@RequestBody CommonRequestObject commonRequest) {
        AuditLogEntry config = RequestMapperUtil.map(commonRequest, AuditLogEntry.class);
        if (config.getId() == null || config.getId().isBlank()) {
            throw new IllegalArgumentException(ReportsConstants.AUDIT_LOG_ID_REQUIRED);
        }
        AuditLogEntry result = auditLogService.getAuditlogById(config.getId());
        return ApiResponseHelper.ok(ReportsConstants.REPORT_CONFIG_FETCH_SUCCESS, result);
    }

    @PostMapping("/search")
    public ResponseEntity<CommonResponseObject> search(@RequestBody CommonRequestObject requestObj) {
        ArchivalSearchRequest payload = RequestMapperUtil.map(requestObj, ArchivalSearchRequest.class);
        payload.setCollectionName(ReportsConstants.COLLECTION_AUDIT_LOG);
        ArchivalSearchResponse response = archivalSearchService.search(payload);
        return ApiResponseHelper.ok("Audit log search completed", response);
    }
}
