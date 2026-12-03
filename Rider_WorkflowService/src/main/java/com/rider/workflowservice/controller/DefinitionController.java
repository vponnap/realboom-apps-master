package com.rider.workflowservice.controller;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.security.TenantAccessConstants;
import com.rider.workflowservice.dto.DefinitionXmlRequest;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.service.ProcessDefinitionService;
import com.rider.workflowservice.service.ProcessMigrationService;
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
import java.util.Set;
import java.util.function.Supplier;

/**
 * Process definitions: look at them, check an edited file, and deploy a new version.
 *
 * <p>Reading is open to any signed-in staff account (not the CUSTOMER / DRIVER personas). Checking
 * and deploying are limited to {@code workflow.definitions.deploy-roles} (default SUPER_ADMIN),
 * because a deployed definition changes how every later instance behaves.
 */
@RestController
@RequestMapping("/api/v1/workflow/definitions")
@RequiredArgsConstructor
public class DefinitionController {

    private static final Set<String> END_USER_ROLES = Set.of(CommonConstants.CUSTOMER_ROLE, CommonConstants.DRIVER_ROLE);

    private final ProcessDefinitionService definitions;
    private final ProcessMigrationService migration;

    /** Whether a deploy must say what changed and why; the note becomes the version's change log entry. */
    @Value("${workflow.definitions.require-note:true}")
    private boolean requireNote;

    /** Whether a change must be proposed and approved by a second person instead of deployed directly. */
    @Value("${workflow.definitions.require-approval:false}")
    private boolean requireApproval;

    @Value("${workflow.definitions.deploy-roles:SUPER_ADMIN}")
    private List<String> deployRoles;

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return staff(caller, definitions::list);
    }

    /** What the editor needs to know about how changes are made: whether they need approval and a note. */
    @GetMapping("/settings")
    public ResponseEntity<ResponseObject> settings(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return staff(caller, () -> java.util.Map.of("requireApproval", requireApproval, "requireNote", requireNote));
    }

    @GetMapping("/{key}")
    public ResponseEntity<ResponseObject> get(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                              @PathVariable String key,
                                              @RequestParam(required = false) Integer version) {
        return staff(caller, () -> definitions.get(key, version));
    }

    @GetMapping("/{key}/graph")
    public ResponseEntity<ResponseObject> graph(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                @PathVariable String key,
                                                @RequestParam(required = false) Integer version) {
        return staff(caller, () -> definitions.graph(key, version));
    }

    /** Checks edited XML; changes nothing. */
    @PostMapping("/validate")
    public ResponseEntity<ResponseObject> validate(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                   @Valid @RequestBody DefinitionXmlRequest request) {
        return deployer(caller, () -> definitions.validate(request.xml(), caller.tenantId()));
    }

    /** The graph of edited XML, for the live preview; changes nothing. */
    @PostMapping("/graph")
    public ResponseEntity<ResponseObject> previewGraph(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                       @Valid @RequestBody DefinitionXmlRequest request) {
        return deployer(caller, () -> definitions.graphOf(request.xml()));
    }

    /** Deploys the XML as a new version of its process key. */
    @PostMapping
    public ResponseEntity<ResponseObject> deploy(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                 @Valid @RequestBody DefinitionXmlRequest request) {
        return deployer(caller, () -> {
            if (requireApproval) {
                throw new com.rider.workflowservice.exception.WorkflowException(
                        "Changes to a workflow need a second person's approval: propose the change instead of deploying it.");
            }
            if (requireNote && (request.note() == null || request.note().isBlank())) {
                throw new com.rider.workflowservice.exception.WorkflowException("Say what changed and why (a short change note).");
            }
            return definitions.deploy(request.xml(), caller.userId(), request.note(), null, caller.tenantId());
        });
    }

    /**
     * Moves requests still running on an older version of this flow onto its latest version. {@code dryRun=true}
     * (the default) only reports what would move; {@code dryRun=false} moves them.
     */
    @PostMapping("/{key}/migrate")
    public ResponseEntity<ResponseObject> migrate(@RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                  @PathVariable String key,
                                                  @RequestParam(defaultValue = "true") boolean dryRun) {
        return deployer(caller, () -> migration.migrate(key, dryRun, caller.userId()));
    }

    private ResponseEntity<ResponseObject> staff(AuthPrincipal caller, Supplier<Object> action) {
        if (caller == null || (caller.role() != null && END_USER_ROLES.contains(caller.role()))) {
            return forbidden("Process definitions can only be viewed by staff accounts.");
        }
        return ok(action.get());
    }

    private ResponseEntity<ResponseObject> deployer(AuthPrincipal caller, Supplier<Object> action) {
        if (caller == null || caller.role() == null || !deployRoles.contains(caller.role())) {
            return forbidden("Only " + String.join(", ", deployRoles) + " can check or deploy process definitions.");
        }
        return ok(action.get());
    }

    private static ResponseEntity<ResponseObject> ok(Object body) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(body).build());
    }

    private static ResponseEntity<ResponseObject> forbidden(String message) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ResponseObject.builder().status(false).errorMsg(message).build());
    }
}
