package com.railcab.ims.security.rbac;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface RbacServiceUseCase {

    record CreateRoleInput(String code, String name, Set<PermissionCode> permissions,
                            Map<PermissionCode, BigDecimal> thresholds, String actorId) {}
    record RoleOutput(Role role) {}
    RoleOutput createRole(CreateRoleInput input);

    record ListRolesInput() {}
    record ListRolesOutput(List<Role> roles) {}
    ListRolesOutput listRoles(ListRolesInput input);

    record AddSoDRuleInput(String roleCodeA, String roleCodeB, boolean hardBlock, String actorId) {}
    RoleOutput addSoDRule(AddSoDRuleInput input);

    record AssignRoleInput(String userId, String roleId, Set<String> scopeEntityIds, Set<String> scopeSiteIds,
                            Set<String> scopeItemCategoryIds, Instant effectiveFrom, Instant effectiveUntil,
                            String delegatedFromUserId, boolean sodOverrideAcknowledged, String actorId) {}
    record AssignmentOutput(RoleAssignment assignment) {}
    AssignmentOutput assignRole(AssignRoleInput input);

    record RevokeAssignmentInput(String assignmentId, String actorId) {}
    AssignmentOutput revokeAssignment(RevokeAssignmentInput input);

    record CheckPermissionInput(String userId, PermissionCode permission, String entityId, String siteId,
                                 BigDecimal amount) {}
    record CheckPermissionOutput(boolean allowed, boolean requiresApproval, String reason) {}
    CheckPermissionOutput checkPermission(CheckPermissionInput input);

    record SignInput(String actorId, String printedName, String actionMeaning, String subjectType, String subjectId) {}
    record SignatureOutput(ElectronicSignature signature) {}
    SignatureOutput sign(SignInput input);

    record GrantBreakGlassInput(String actorId, PermissionCode permission, String justification) {}
    record BreakGlassOutput(BreakGlassElevation elevation) {}
    BreakGlassOutput grantBreakGlass(GrantBreakGlassInput input);

    record ReviewBreakGlassInput(String elevationId, String reviewerId, String notes) {}
    BreakGlassOutput reviewBreakGlass(ReviewBreakGlassInput input);
}
