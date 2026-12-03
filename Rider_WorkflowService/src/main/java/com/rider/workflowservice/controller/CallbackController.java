package com.rider.workflowservice.controller;

import com.rider.workflowservice.security.TenantAccessConstants;
import com.rider.workflowservice.callback.CallbackOutboxService;
import com.rider.workflowservice.callback.CallbackRecord;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Makes callbacks the owner never received visible, so a lost decision is something an operator can see and act on. */
@RestController
@RequestMapping("/api/v1/workflow/callbacks")
@RequiredArgsConstructor
public class CallbackController {

    private final CallbackOutboxService callbacks;

    /** Callbacks that ran out of delivery attempts (newest first). SUPER_ADMIN or a backend service only. */
    @GetMapping("/failed")
    public ResponseEntity<ResponseObject> failed(@RequestParam(defaultValue = "50") int limit,
                                                   @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        if (!caller.isService() && !caller.isElevated()) {
            throw new ForbiddenException("Only a super admin can see undelivered workflow callbacks.");
        }
        List<CallbackRecord> failed = callbacks.failed(limit, caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(failed).build());
    }
}
