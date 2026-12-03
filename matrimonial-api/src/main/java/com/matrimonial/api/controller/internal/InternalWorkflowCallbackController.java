package com.matrimonial.api.controller.internal;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.service.workflow.WorkflowDecision;
import com.matrimonial.api.service.workflow.WorkflowDecisionDispatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives the end-of-flow decision from Rider_WorkflowService. Reachable only with its service token (see
 * InternalServiceSecurityConfig). Answers 2xx once applied, and 422 for an unknown subject type so the workflow
 * service keeps the callback as undelivered rather than dropping the decision.
 */
@RestController
@RequestMapping(ApiPaths.INTERNAL_BASE + "/workflow")
@RequiredArgsConstructor
public class InternalWorkflowCallbackController {

    private final WorkflowDecisionDispatcher dispatcher;

    @PostMapping("/callback")
    public ResponseEntity<Void> callback(@RequestBody WorkflowDecision decision) {
        return dispatcher.dispatch(decision)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).build();
    }
}
