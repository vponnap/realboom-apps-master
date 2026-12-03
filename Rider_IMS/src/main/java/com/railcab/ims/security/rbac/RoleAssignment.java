package com.railcab.ims.security.rbac;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.common.AuditInfo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §3.4: "Roles are assigned to users with a scope... a time-boxed transfer of a role assignment to
 * a covering user" (delegation) is expressed here by setting {@code effectiveUntil}. Empty scope
 * sets mean "wildcard — every entity/site/item-group" (§3.4 "Wildcards allowed").
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class RoleAssignment {
    private String id;
    private String userId;
    private String roleId;

    @Builder.Default
    private Set<String> scopeEntityIds = new HashSet<>();
    @Builder.Default
    private Set<String> scopeSiteIds = new HashSet<>();
    @Builder.Default
    private Set<String> scopeItemCategoryIds = new HashSet<>();

    private Instant effectiveFrom;
    /** Null = permanent assignment. Non-null = a delegation window (§3.4 "Delegation"). */
    private Instant effectiveUntil;
    private String delegatedFromUserId;

    @Builder.Default
    private boolean active = true;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    public boolean isCurrentlyEffective(Instant asOf) {
        if (!active) {
            return false;
        }
        if (effectiveFrom != null && asOf.isBefore(effectiveFrom)) {
            return false;
        }
        return effectiveUntil == null || !asOf.isAfter(effectiveUntil);
    }

    public boolean coversEntity(String entityId) {
        return scopeEntityIds.isEmpty() || entityId == null || scopeEntityIds.contains(entityId);
    }

    public boolean coversSite(String siteId) {
        return scopeSiteIds.isEmpty() || siteId == null || scopeSiteIds.contains(siteId);
    }
}
