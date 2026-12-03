package com.railcab.franchise.domain.named;

import java.util.List;
import java.util.Optional;

/** Port to the named plans of an organization; every call is limited to that organization. */
public interface NamedPlanStore {

    Optional<NamedPlan> find(String tenantId, NamedPlanKind kind, String planCode);

    /** The plan of this name, ignoring case. */
    Optional<NamedPlan> findByName(String tenantId, NamedPlanKind kind, String name);

    /**
     * The plans of one kind, by name, at most {@link NamedPlanConstants#MAX_LIST}.
     *
     * @param applicationCode only the plans of this application; null or blank for every application
     */
    List<NamedPlan> list(String tenantId, NamedPlanKind kind, String applicationCode);

    /** @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when the code or the name is taken */
    NamedPlan insert(NamedPlan plan, String actorUserId);

    /** @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when it was changed meanwhile or the name is taken */
    NamedPlan rename(NamedPlan plan, long expectedVersion);
}
