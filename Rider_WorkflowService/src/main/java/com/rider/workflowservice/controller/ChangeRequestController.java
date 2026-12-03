package com.rider.workflowservice.controller;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.security.TenantAccessConstants;
import com.rider.workflowservice.changerequest.ChangeRequestPage;
import com.rider.workflowservice.changerequest.ChangeRequestService;
import com.rider.workflowservice.changerequest.DecisionRequest;
import com.rider.workflowservice.changerequest.SubmitChangeRequest;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.security.AuthPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Maker-checker change requests (see {@link ChangeRequestService}). Who may call which endpoint is a gateway
 * privilege decision; here the only rules are the ones about the person: the maker cannot review their own request,
 * only the maker can withdraw, and a reviewer must be offered the review step.
 */
@RestController
@RequestMapping("/api/v1/workflow/change-requests")
@RequiredArgsConstructor
public class ChangeRequestController {

    private final ChangeRequestService changeRequests;

    /** A maker proposes a change; the caller is the maker. */
    @PostMapping
    public ResponseEntity<ResponseObject> submit(@Valid @RequestBody SubmitChangeRequest request,
                                                 @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ok(changeRequests.submit(request, caller)));
    }

    /** One page of requests, newest first; the total is in the {@code X-Total-Count} header. */
    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String subjectType,
                                               @RequestParam(required = false) String subjectId,
                                               @RequestParam(defaultValue = "false") boolean mine,
                                               @RequestParam(defaultValue = "false") boolean pendingForMe,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size,
                                               @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        ChangeRequestPage result = changeRequests.list(status, subjectType, subjectId, mine, pendingForMe, page, size, caller);
        return ResponseEntity.ok().header(CommonConstants.TOTAL_COUNT_HEADER, String.valueOf(result.total())).body(ok(result));
    }

    /** One request with both snapshots and the field-level difference. */
    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id,
                                              @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return ResponseEntity.ok(ok(changeRequests.get(id, caller)));
    }

    /** A checker approves; the owner is then told to apply the change. The comment is optional. */
    @PostMapping("/{id}/approve")
    public ResponseEntity<ResponseObject> approve(@PathVariable String id,
                                                  @RequestBody(required = false) DecisionRequest request,
                                                  @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return ResponseEntity.ok(ok(changeRequests.approve(id, request == null ? null : request.comment(), caller)));
    }

    /** A checker rejects; a comment is required (400 without). */
    @PostMapping("/{id}/reject")
    public ResponseEntity<ResponseObject> reject(@PathVariable String id,
                                                 @RequestBody(required = false) DecisionRequest request,
                                                 @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return ResponseEntity.ok(ok(changeRequests.reject(id, request == null ? null : request.comment(), caller)));
    }

    /** The maker takes a still-pending request back. */
    @PostMapping("/{id}/withdraw")
    public ResponseEntity<ResponseObject> withdraw(@PathVariable String id,
                                                   @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return ResponseEntity.ok(ok(changeRequests.withdraw(id, caller)));
    }

    /** The history of the request's review: submit, claims, decision and comment, apply result. */
    @GetMapping("/{id}/timeline")
    public ResponseEntity<ResponseObject> timeline(@PathVariable String id,
                                                   @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return ResponseEntity.ok(ok(changeRequests.timeline(id, caller)));
    }

    private static ResponseObject ok(Object body) {
        return ResponseObject.builder().status(true).object(body).build();
    }
}
