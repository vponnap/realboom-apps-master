package com.rider.onboardingservice.readiness.adapter.in;

import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.readiness.application.OnboardingReadinessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal readiness facts of this service for Rider_UAM's application readiness combiner (docs/APPLICATION_READINESS.md).
 * Service-to-service only: the {@code /api/v1/internal} prefix is guarded by
 * {@link com.rider.onboardingservice.security.JwtAuthFilter}, which accepts only a bearer token of the backend SERVICE
 * identity, and the gateway does not route that prefix. Not in the privilege catalog on purpose. Read-only.
 */
@RestController
@Tag(name = "Internal: readiness", description = "Service-to-service only")
public class InternalReadinessController {

    private final OnboardingReadinessService readinessService;

    public InternalReadinessController(OnboardingReadinessService readinessService) {
        this.readinessService = readinessService;
    }

    @GetMapping(ReadinessWebConstants.READINESS_PATH)
    @Operation(summary = "Onboarding readiness of one application for one organization",
            description = "Checks ONBOARDING_TYPE_ACTIVE, ONBOARDING_SCHEMA_PUBLISHED and ONBOARDING_REVIEW_PROCESS_AVAILABLE. "
                    + "Facts only; a missing configuration is FAIL, a check that could not be evaluated is UNKNOWN, an "
                    + "application without onboarding types gets NOT_APPLICABLE for every check.")
    @ApiResponse(responseCode = "200", description = "The report")
    @ApiResponse(responseCode = "400", description = "applicationCode or tenantId missing or blank")
    @ApiResponse(responseCode = "401", description = "Not the backend service identity")
    public ResponseEntity<ResponseObject> readiness(
            @Parameter(description = "Business application code, e.g. PASUPU_KUMKUMA_MATRIMONY_APP")
            @RequestParam(name = ReadinessWebConstants.PARAM_APPLICATION_CODE, required = false) String applicationCode,
            @Parameter(description = "Organization id")
            @RequestParam(name = ReadinessWebConstants.PARAM_TENANT_ID, required = false) String tenantId) {
        if (!StringUtils.hasText(applicationCode) || !StringUtils.hasText(tenantId)) {
            throw new OnboardingException(ReadinessWebConstants.MSG_PARAMS_REQUIRED);
        }
        return ResponseEntity.ok(ResponseObject.success(
                ReadinessResponse.from(readinessService.evaluate(applicationCode, tenantId))));
    }
}
