package com.railcab.ims.security.rbac;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.security.ActorContext;

/** §5.14 Security, roles & audit (SEC). */
@RestController
public class RbacController {

    private final RbacServiceUseCase service;
    private final ActorContext actorContext;

    public RbacController(RbacServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record CreateRoleRequest(String code, String name, Set<PermissionCode> permissions,
            Map<PermissionCode, BigDecimal> thresholds) {}
    public record AddSoDRuleRequest(String roleCodeA, String roleCodeB, boolean hardBlock) {}
    public record AssignRoleRequest(String userId, String roleId, Set<String> scopeEntityIds,
            Set<String> scopeSiteIds, Set<String> scopeItemCategoryIds, Instant effectiveFrom, Instant effectiveUntil,
            String delegatedFromUserId, boolean sodOverrideAcknowledged) {}
    public record CheckPermissionRequest(String userId, PermissionCode permission, String entityId, String siteId,
            BigDecimal amount) {}
    public record SignRequest(String printedName, String actionMeaning, String subjectType, String subjectId) {}
    public record GrantBreakGlassRequest(PermissionCode permission, String justification) {}
    public record ReviewBreakGlassRequest(String notes) {}

    @PostMapping("/v1/security/roles")
    public Role createRole(@RequestBody CreateRoleRequest r) {
        return service.createRole(new RbacServiceUseCase.CreateRoleInput(r.code(), r.name(), r.permissions(),
                r.thresholds(), actorContext.currentActorId())).role();
    }

    @GetMapping("/v1/security/roles")
    public List<Role> listRoles() {
        return service.listRoles(new RbacServiceUseCase.ListRolesInput()).roles();
    }

    @PostMapping("/v1/security/sod-rules")
    public Role addSoDRule(@RequestBody AddSoDRuleRequest r) {
        return service.addSoDRule(new RbacServiceUseCase.AddSoDRuleInput(r.roleCodeA(), r.roleCodeB(), r.hardBlock(),
                actorContext.currentActorId())).role();
    }

    @PostMapping("/v1/security/role-assignments")
    public RoleAssignment assign(@RequestBody AssignRoleRequest r) {
        return service.assignRole(new RbacServiceUseCase.AssignRoleInput(r.userId(), r.roleId(), r.scopeEntityIds(),
                r.scopeSiteIds(), r.scopeItemCategoryIds(), r.effectiveFrom(), r.effectiveUntil(),
                r.delegatedFromUserId(), r.sodOverrideAcknowledged(), actorContext.currentActorId())).assignment();
    }

    @PostMapping("/v1/security/role-assignments/{id}/revoke")
    public RoleAssignment revoke(@PathVariable String id) {
        return service.revokeAssignment(new RbacServiceUseCase.RevokeAssignmentInput(id, actorContext.currentActorId())).assignment();
    }

    @PostMapping("/v1/security/check-permission")
    public RbacServiceUseCase.CheckPermissionOutput checkPermission(@RequestBody CheckPermissionRequest r) {
        return service.checkPermission(new RbacServiceUseCase.CheckPermissionInput(r.userId(), r.permission(),
                r.entityId(), r.siteId(), r.amount()));
    }

    @PostMapping("/v1/security/signatures")
    public ElectronicSignature sign(@RequestBody SignRequest r) {
        return service.sign(new RbacServiceUseCase.SignInput(actorContext.currentActorId(), r.printedName(),
                r.actionMeaning(), r.subjectType(), r.subjectId())).signature();
    }

    @PostMapping("/v1/security/break-glass")
    public BreakGlassElevation grantBreakGlass(@RequestBody GrantBreakGlassRequest r) {
        return service.grantBreakGlass(new RbacServiceUseCase.GrantBreakGlassInput(actorContext.currentActorId(),
                r.permission(), r.justification())).elevation();
    }

    @PostMapping("/v1/security/break-glass/{id}/review")
    public BreakGlassElevation reviewBreakGlass(@PathVariable String id, @RequestBody ReviewBreakGlassRequest r) {
        return service.reviewBreakGlass(new RbacServiceUseCase.ReviewBreakGlassInput(id, actorContext.currentActorId(),
                r.notes())).elevation();
    }
}
