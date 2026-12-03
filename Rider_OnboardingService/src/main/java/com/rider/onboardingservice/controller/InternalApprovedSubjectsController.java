package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.service.ApprovedSubjectsConstants;
import com.rider.onboardingservice.service.ApprovedSubjectsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Tells another Rider service which accounts finished onboarding (an APPROVED submission of a type). Service-to-service only:
 * the /api/v1/internal prefix is guarded by {@link com.rider.onboardingservice.security.JwtAuthFilter}, which accepts only the
 * backend SERVICE identity and takes the organization from the {@code X-Tenant-Id} header that identity forwards.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Internal: submissions", description = "Service-to-service only")
public class InternalApprovedSubjectsController {

    private final ApprovedSubjectsService approvedSubjectsService;

    @GetMapping(ApprovedSubjectsConstants.APPROVED_SUBJECTS_PATH)
    @Operation(summary = "Which of these accounts finished onboarding",
            description = "The ids among subjectIds (comma separated, at most 200) that have an APPROVED submission of typeCode "
                    + "in the caller's organization: every review step passed and the account was created.")
    @ApiResponse(responseCode = "200", description = "The approved ids (possibly none)")
    @ApiResponse(responseCode = "400", description = "No type, or too many ids")
    @ApiResponse(responseCode = "401", description = "Not the backend service identity")
    public ResponseEntity<ResponseObject> approvedSubjects(@RequestParam(required = false) String typeCode,
                                                           @RequestParam(required = false) List<String> subjectIds) {
        return ResponseEntity.ok(ResponseObject.success(List.copyOf(approvedSubjectsService.approvedSubjects(typeCode, subjectIds))));
    }
}
