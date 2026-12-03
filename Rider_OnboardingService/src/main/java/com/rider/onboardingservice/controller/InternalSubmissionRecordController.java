package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.RecordSubmissionRequest;
import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.service.RecordedSubmission;
import com.rider.onboardingservice.service.SubmissionRecordConstants;
import com.rider.onboardingservice.service.SubmissionRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets another Rider service record a signup it completed itself (for example matrimonial-api after an agent added a
 * customer) as an approved submission. Service-to-service only: the /api/v1/internal prefix is guarded by
 * {@link com.rider.onboardingservice.security.JwtAuthFilter}, which accepts only the backend SERVICE identity and takes
 * the organization from the {@code X-Tenant-Id} header that identity forwards.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Internal: submissions", description = "Service-to-service only")
public class InternalSubmissionRecordController {

    private final SubmissionRecordService submissionRecordService;

    @PostMapping(SubmissionRecordConstants.RECORD_PATH)
    @Operation(summary = "Record a signup completed elsewhere as an approved submission",
            description = "Creates the submission (201) or, when one of this type already exists for the account in the "
                    + "caller's organization, updates it (200). Starts no review, provisions nothing, notifies no one.")
    @ApiResponse(responseCode = "201", description = "Recorded as a new submission")
    @ApiResponse(responseCode = "200", description = "Existing submission updated")
    @ApiResponse(responseCode = "400", description = "Invalid body, or the type is not active")
    @ApiResponse(responseCode = "401", description = "Not the backend service identity")
    @ApiResponse(responseCode = "404", description = "Unknown type, or no published form")
    @ApiResponse(responseCode = "409", description = "A submission for the account is under review")
    public ResponseEntity<ResponseObject> record(@Valid @RequestBody RecordSubmissionRequest request) {
        RecordedSubmission recorded = submissionRecordService.record(request);
        return ResponseEntity.status(recorded.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ResponseObject.success(recorded.submission()));
    }
}
