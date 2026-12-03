package com.railcab.reports.readiness.adapter.in.web;

import java.util.regex.Pattern;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.InvalidDataException;
import com.railcab.reports.readiness.application.ReportsReadinessService;
import com.railcab.reports.util.web.ApiResponseHelper;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Application-readiness facts for Rider_UAM's readiness combiner ({@code GET /api/v1/reports/internal/readiness}).
 * Service token only ({@code InternalServiceAuthFilter}), not in the privilege catalogue, read-only. The organization
 * comes from the {@code tenantId} parameter: the caller is a trusted internal service asking about a given organization.
 */
@RestController
@RequestMapping(ReadinessApiPaths.BASE)
@Tag(name = ReadinessApiPaths.TAG, description = "Reports setup facts per application and organization")
public class InternalReadinessController {

    private static final Pattern TENANT_ID = Pattern.compile(ReadinessApiPaths.TENANT_ID_PATTERN);

    private final ReportsReadinessService readiness;

    public InternalReadinessController(ReportsReadinessService readiness) {
        this.readiness = readiness;
    }

    /** The reports readiness facts of one application in one organization. */
    @GetMapping(ReadinessApiPaths.READINESS)
    @Operation(summary = "Reports readiness facts for one application and one organization",
            description = "Never fails for a missing configuration (that is a FAIL check); a fact that could not be read "
                    + "is UNKNOWN; an application code outside the catalogue is NOT_APPLICABLE for every check.")
    @ApiResponse(responseCode = "200", description = "responseObject is the readiness report.")
    @ApiResponse(responseCode = "400", description = "INVALID_DATA: applicationCode or tenantId blank or malformed.")
    @ApiResponse(responseCode = "401", description = "Missing or wrong X-Rider-Service-Token.")
    public ResponseEntity<CommonResponseObject> readiness(
            @Parameter(description = "Rider_UAM application code (the reports productName)",
                    example = "PASUPU_KUMKUMA_MATRIMONY_APP")
            @RequestParam(name = ReadinessApiPaths.APPLICATION_PARAM, required = false) String applicationCode,
            @Parameter(description = "Organization id", example = "default")
            @RequestParam(name = ReadinessApiPaths.TENANT_PARAM, required = false) String tenantId) {
        String code = required(applicationCode, ReadinessApiPaths.APPLICATION_PARAM);
        String tenant = required(tenantId, ReadinessApiPaths.TENANT_PARAM);
        if (code.length() > ReadinessApiPaths.MAX_CODE_LENGTH) {
            throw new InvalidDataException(ReadinessApiPaths.APPLICATION_PARAM + ReadinessApiPaths.MSG_TOO_LONG);
        }
        if (!TENANT_ID.matcher(tenant).matches()) {
            throw new InvalidDataException(ReadinessApiPaths.TENANT_PARAM + ReadinessApiPaths.MSG_INVALID_TENANT);
        }
        return ApiResponseHelper.ok(ReadinessApiPaths.MSG_EVALUATED,
                ReadinessResponse.from(readiness.evaluate(code, tenant)));
    }

    private static String required(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new InvalidDataException(name + ReadinessApiPaths.MSG_REQUIRED);
        }
        return value.trim();
    }
}
