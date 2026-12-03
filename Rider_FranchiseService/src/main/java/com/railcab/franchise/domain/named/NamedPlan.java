package com.railcab.franchise.domain.named;

import com.railcab.franchise.domain.FranchiseException;

/**
 * One named plan of an organization: the name people see and the application it is for. Its terms are the rules of scope PLAN with
 * this code (fee schedule, commission plan or referral plan by {@code kind}), versioned and dated like every other rule.
 *
 * @param planCode        upper case letters, digits and underscores; unique per organization and kind, never changed
 * @param name            unique per organization and kind, ignoring case
 * @param applicationCode the vertical its rules are for, upper case
 * @param version         optimistic-lock counter
 */
public record NamedPlan(String id, String tenantId, NamedPlanKind kind, String planCode, String name, String applicationCode, long version) {

    public NamedPlan {
        if (id == null || id.isBlank() || tenantId == null || tenantId.isBlank() || kind == null) {
            throw FranchiseException.invalid("A named plan needs an id, an organization and a kind");
        }
        if (planCode == null || planCode.isBlank()) {
            throw FranchiseException.invalid("A named plan needs a code");
        }
        if (name == null || name.isBlank()) {
            throw FranchiseException.invalid("The plan name is required");
        }
        if (applicationCode == null || applicationCode.isBlank()) {
            throw FranchiseException.invalid("A named plan needs an application");
        }
        name = name.trim();
        applicationCode = applicationCode.trim();
    }

    /** The same plan with another name. */
    public NamedPlan withName(String newName) {
        return new NamedPlan(id, tenantId, kind, planCode, newName, applicationCode, version);
    }
}
