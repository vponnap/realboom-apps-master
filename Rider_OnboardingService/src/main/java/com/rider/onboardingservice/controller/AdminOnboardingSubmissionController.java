package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.service.OnboardingDocumentService;
import com.rider.onboardingservice.service.OnboardingSubmissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only admin view of every onboarding submission (customers, drivers, any status) -- the
 * "who has onboarded" list, complementing AdminOnboardingReviewController's open-reviews-only
 * view. Guarded by {@link com.rider.onboardingservice.security.AdminJwtAuthFilter} via the /admin prefix.
 */
@RestController
@RequestMapping("/api/v1/onboarding/admin/onboarding-submissions")
@RequiredArgsConstructor
public class AdminOnboardingSubmissionController {

    private final OnboardingSubmissionService onboardingSubmissionService;
    private final OnboardingDocumentService onboardingDocumentService;

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(value = "type", required = false) String type,
                                               @RequestParam(value = "status", required = false) String status,
                                               @RequestParam(value = "q", required = false) String query,
                                               @RequestParam(value = "page", defaultValue = "0") int page,
                                               @RequestParam(value = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(
                onboardingSubmissionService.listSubmissions(type, status, query, page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable("id") String id) {
        var entity = onboardingSubmissionService.getById(id);
        var detail = onboardingSubmissionService.toResponse(entity);
        detail.setDocuments(onboardingDocumentService.describeDocuments(entity));
        return ResponseEntity.ok(ResponseObject.success(detail));
    }

    /** Re-runs account/profile setup for a submission that is APPROVED or ACCOUNT_CREATION_FAILED. */
    @org.springframework.web.bind.annotation.PostMapping("/{id}/retry-provisioning")
    public ResponseEntity<ResponseObject> retryProvisioning(@PathVariable("id") String id) {
        return ResponseEntity.ok(ResponseObject.success(onboardingSubmissionService.retryProvisioning(id)));
    }

    /** Streams one uploaded document (stored in Rider_DMS) back to the admin viewing the submission. */
    @GetMapping("/{id}/documents/{fieldKey}")
    public ResponseEntity<byte[]> document(@PathVariable("id") String id, @PathVariable("fieldKey") String fieldKey) {
        var file = onboardingDocumentService.download(id, fieldKey);
        MediaType mediaType = StringUtils.hasText(file.contentType())
                ? MediaType.parseMediaType(file.contentType())
                : MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(StringUtils.hasText(file.fileName()) ? file.fileName() : fieldKey).build().toString())
                .body(file.bytes());
    }
}
