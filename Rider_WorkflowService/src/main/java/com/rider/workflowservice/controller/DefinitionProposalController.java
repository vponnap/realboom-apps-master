package com.rider.workflowservice.controller;

import com.rider.workflowservice.security.TenantAccessConstants;
import com.rider.workflowservice.dto.DefinitionXmlRequest;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.service.DefinitionProposalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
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

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Changes to a workflow that wait for a second person (see {@link DefinitionProposalService}). Everything here is for
 * the people allowed to deploy ({@code workflow.definitions.deploy-roles}).
 */
@RestController
@RequestMapping("/api/v1/workflow/definitions/proposals")
@RequiredArgsConstructor
public class DefinitionProposalController {

    private final DefinitionProposalService proposals;

    @Value("${workflow.definitions.deploy-roles:SUPER_ADMIN}")
    private List<String> deployRoles;

    @Value("${workflow.definitions.require-note:true}")
    private boolean requireNote;

    /** Proposes a change: the XML is checked now, and it is deployed once someone else approves it. */
    @PostMapping
    public ResponseEntity<ResponseObject> propose(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                  @Valid @RequestBody DefinitionXmlRequest request) {
        return allowed(caller, () -> {
            if (requireNote && (request.note() == null || request.note().isBlank())) {
                throw new WorkflowException("Say what changed and why (a short change note).");
            }
            return proposals.propose(request.xml(), request.note(), caller.userId());
        }, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                               @RequestParam(required = false) String key,
                                               @RequestParam(required = false) String status) {
        return allowed(caller, () -> proposals.list(key, status), HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller, @PathVariable String id) {
        return allowed(caller, () -> proposals.get(id), HttpStatus.OK);
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ResponseObject> approve(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller, @PathVariable String id) {
        return allowed(caller, () -> proposals.approve(id, caller.userId()), HttpStatus.OK);
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<ResponseObject> reject(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller, @PathVariable String id,
                                                 @RequestBody Map<String, String> body) {
        return allowed(caller, () -> {
            proposals.reject(id, caller.userId(), body == null ? null : body.get("reason"));
            return null;
        }, HttpStatus.OK);
    }

    @PostMapping("/{id}/withdraw")
    public ResponseEntity<ResponseObject> withdraw(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller, @PathVariable String id) {
        return allowed(caller, () -> {
            proposals.withdraw(id, caller.userId());
            return null;
        }, HttpStatus.OK);
    }

    private ResponseEntity<ResponseObject> allowed(AuthPrincipal caller, Supplier<Object> action, HttpStatus success) {
        if (caller == null || caller.role() == null || !deployRoles.contains(caller.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ResponseObject.builder().status(false)
                    .errorMsg("Only " + String.join(", ", deployRoles) + " can propose or decide process definition changes.").build());
        }
        return ResponseEntity.status(success).body(ResponseObject.builder().status(true).object(action.get()).build());
    }
}
