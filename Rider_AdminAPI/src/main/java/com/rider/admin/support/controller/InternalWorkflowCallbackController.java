package com.rider.admin.support.controller;

import com.rider.admin.support.SupportConstants;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.support.dto.WorkflowCallbackRequest;
import com.rider.admin.support.service.SupportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Called BY Rider_WorkflowService's WorkflowCallbackListener when a generic-review task
 * completes. Guarded by {@link com.rider.admin.shared.security.InternalJwtAuthFilter} via the
 * /internal prefix (shared platform jwt.secret -- the same secret WorkflowService's callback
 * listener signs its outbound POST with, and the same one WorkflowWebClientConfig signs
 * AdminAPI's own outbound calls with).
 *
 * Only acts on subjectType == SUPPORT_TICKET (no-op 200 otherwise) -- mirrors
 * Rider_OnboardingService's InternalWorkflowCallbackController: this generic callback URL
 * pattern could in principle be shared across consumers, though in practice each service
 * registers its OWN callbackUrl per instance, so this filter is defense-in-depth, not
 * load-bearing.
 */
// Hardcoded "/api" here (excluded from ApiVersionConfig's /api/v1 auto-prefix, see that class)
// to preserve the exact path this internal, service-to-service-only callback had under the old
// server.servlet.context-path=/api setting -- SupportService builds this same callbackUrl as
// selfUrl + "/api/internal/workflow-callback".
@RestController
@RequestMapping(SupportConstants.WORKFLOW_CALLBACK_PATH)
@RequiredArgsConstructor
@Slf4j
public class InternalWorkflowCallbackController {


    private final SupportService supportService;

    @PostMapping
    public ResponseEntity<ResponseObject> handleCallback(@RequestBody WorkflowCallbackRequest request) {
        if (!SupportConstants.SUBJECT_TYPE.equals(request.getSubjectType())) {
            log.debug("Ignoring workflow callback for unrelated subjectType={}", request.getSubjectType());
            return ResponseEntity.ok(ResponseObject.success(null));
        }

        String reason = request.getVariables() != null
                ? String.valueOf(request.getVariables().getOrDefault("reason", null))
                : null;
        if ("null".equals(reason)) {
            reason = null;
        }
        supportService.applyWorkflowDecision(request.getSubjectId(), request.getInstanceId(), request.getDecision(), reason);
        return ResponseEntity.ok(ResponseObject.success(null));
    }
}
