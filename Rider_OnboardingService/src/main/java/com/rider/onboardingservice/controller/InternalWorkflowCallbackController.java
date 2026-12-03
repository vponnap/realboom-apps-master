package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.dto.WorkflowCallbackRequest;
import com.rider.onboardingservice.service.OnboardingSubmissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Called BY Rider_WorkflowService's callback outbox when a review task completes. Workflow delivers at least once
 * (it retries until this answers 2xx, with the same Idempotency-Key), so applying a decision is idempotent: see
 * {@link OnboardingSubmissionService#applyWorkflowDecision(String, String, String, String)}.
 * Guarded by {@link com.rider.onboardingservice.security.JwtAuthFilter} via the /internal
 * prefix (same shared jwt.secret WorkflowService signs its outbound calls with, if it signs
 * at all).
 */
@RestController
@RequestMapping("/api/v1/internal/workflow-callback")
@RequiredArgsConstructor
@Slf4j
public class InternalWorkflowCallbackController {


    private final OnboardingSubmissionService onboardingSubmissionService;

    @PostMapping
    public ResponseEntity<ResponseObject> handleCallback(@RequestBody WorkflowCallbackRequest request) {
        if (!OnboardingDomainConstants.SUBJECT_TYPE.equals(request.getSubjectType())) {
            // Other future consumers may share this generic process/callback shape — no-op, still 200.
            log.debug("Ignoring workflow callback for unrelated subjectType={}", request.getSubjectType());
            return ResponseEntity.ok(ResponseObject.success(null));
        }

        String reason = request.getVariables() != null
                ? String.valueOf(request.getVariables().getOrDefault("reason", null))
                : null;
        if ("null".equals(reason)) {
            reason = null;
        }
        onboardingSubmissionService.applyWorkflowDecision(request.getSubjectId(), request.getInstanceId(), request.getDecision(), reason);
        return ResponseEntity.ok(ResponseObject.success(null));
    }
}
