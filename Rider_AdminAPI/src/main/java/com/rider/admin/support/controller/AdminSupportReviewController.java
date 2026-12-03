package com.rider.admin.support.controller;

import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.support.dto.ReopenReviewRequest;
import com.rider.admin.support.service.SupportReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Surfaces the pending resolution-confirmation queue for support tickets and lets a supervisor
 * confirm or reject an agent's resolution. Mirrors Rider_OnboardingService's
 * AdminOnboardingReviewController shape closely -- this is the second real consumer of
 * Rider_WorkflowService's generic-review process. Guarded by this service's normal
 * JwtAuthenticationFilter/@PreAuthorize (app.security.jwt-secret), same as every other endpoint
 * under /v1/admin/support/**.
 */
@RestController
@RequestMapping("/api/v1/admin/support/reviews")
@RequiredArgsConstructor
public class AdminSupportReviewController {

    private final SupportReviewService supportReviewService;

    @GetMapping
    public ResponseEntity<ResponseObject> listOpenReviews() {
        return ResponseEntity.ok(ResponseObject.success(supportReviewService.listOpenReviews()));
    }

    @PostMapping("/{ticketId}/confirm")
    public ResponseEntity<ResponseObject> confirm(@PathVariable String ticketId) {
        supportReviewService.confirm(ticketId);
        return ResponseEntity.ok(ResponseObject.success(null, "Resolution confirmation (APPROVED) sent to Rider_WorkflowService."));
    }

    @PostMapping("/{ticketId}/reopen")
    public ResponseEntity<ResponseObject> reopen(@PathVariable String ticketId, @RequestBody ReopenReviewRequest request) {
        supportReviewService.reopen(ticketId, request.getReason());
        return ResponseEntity.ok(ResponseObject.success(null, "Resolution reopen (REJECTED) sent to Rider_WorkflowService."));
    }
}
