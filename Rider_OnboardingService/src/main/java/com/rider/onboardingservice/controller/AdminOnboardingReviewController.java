package com.rider.onboardingservice.controller;

import org.springframework.http.HttpHeaders;
import com.rider.onboardingservice.common.OnboardingCommonConstants;
import com.rider.onboardingservice.dto.RejectRequest;
import com.rider.onboardingservice.dto.ReturnRequest;
import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.service.OnboardingReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Guarded by {@link com.rider.onboardingservice.security.AdminJwtAuthFilter} via the /admin prefix. */
@RestController
@RequestMapping("/api/v1/onboarding/admin/onboarding-reviews")
@RequiredArgsConstructor
public class AdminOnboardingReviewController {

    private final OnboardingReviewService onboardingReviewService;

    @GetMapping
    public ResponseEntity<ResponseObject> listOpenReviews(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return ResponseEntity.ok(ResponseObject.success(onboardingReviewService.listOpenReviews(bearerToken(authorization))));
    }

    @PostMapping("/{submissionId}/approve")
    public ResponseEntity<ResponseObject> approve(@PathVariable String submissionId,
                                                    @RequestAttribute(value = "adminPrincipal", required = false) AuthPrincipal admin,
                                                    @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        onboardingReviewService.approve(submissionId, admin != null ? admin.userId() : null, bearerToken(authorization));
        return ResponseEntity.ok(ResponseObject.success(null, "Review completion (APPROVED) sent to Rider_WorkflowService."));
    }

    @PostMapping("/{submissionId}/reject")
    public ResponseEntity<ResponseObject> reject(@PathVariable String submissionId, @RequestBody RejectRequest request,
                                                   @RequestAttribute(value = "adminPrincipal", required = false) AuthPrincipal admin,
                                                   @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        onboardingReviewService.reject(submissionId, request.getReason(), admin != null ? admin.userId() : null,
                bearerToken(authorization));
        return ResponseEntity.ok(ResponseObject.success(null, "Review completion (REJECTED) sent to Rider_WorkflowService."));
    }

    @PostMapping("/{submissionId}/return")
    public ResponseEntity<ResponseObject> returnForCorrection(@PathVariable String submissionId,
                                                                @RequestBody ReturnRequest request,
                                                                @RequestAttribute(value = "adminPrincipal", required = false) AuthPrincipal admin,
                                                                @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        onboardingReviewService.returnForCorrection(submissionId, request.getReason(),
                admin != null ? admin.userId() : null, bearerToken(authorization));
        return ResponseEntity.ok(ResponseObject.success(null, "Submission returned to the applicant for correction."));
    }

    /** The caller's own token, passed on so Workflow's assignment rules apply to them; null when absent. */
    private static String bearerToken(String authorization) {
        return authorization != null && authorization.startsWith(OnboardingCommonConstants.BEARER_PREFIX) ? authorization.substring(OnboardingCommonConstants.BEARER_PREFIX.length()).trim() : null;
    }
}
