package com.railcab.franchise.domain;

import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.plan.PlanFilter;

/**
 * Port to the franchise plans of an organization; every call is limited to that organization. The plans come back with their
 * stored fields only; the place path ({@code chain}) is added by the application layer from the shared locations.
 */
public interface FranchisePlanStore {

    /** Every plan of the organization, by application, country, state and city. */
    List<FranchisePlan> list(String tenantId);

    /** One page of the organization's plans matching the filter, in a stable order. */
    Paging.Result<FranchisePlan> search(String tenantId, PlanFilter filter, Paging.Query page);

    Optional<FranchisePlan> find(String tenantId, String planId);

    /**
     * Saves a new plan (its id is generated) and returns it.
     *
     * @throws FranchiseException (CONFLICT) when another plan already covers exactly this scope
     */
    FranchisePlan insert(String tenantId, FranchisePlan plan);

    /**
     * Replaces a plan; false when the organization has no such plan.
     *
     * @throws FranchiseException (CONFLICT) when another plan already covers exactly this scope
     */
    boolean update(String tenantId, FranchisePlan plan);

    /** False when the organization has no such plan. */
    boolean delete(String tenantId, String planId);

    /**
     * True when another plan of the organization (not {@code plan.id()}) has exactly the same scope for the same application: the
     * same place, the same type default (type, parent or country), or the same country / general plan.
     */
    boolean existsSameScope(String tenantId, FranchisePlan plan);

    /**
     * The plans of the application that could apply to a place: its own and its parents' plans, the type defaults under them for
     * {@code scopeType} and in the country, the country's plan and the general plan.
     */
    List<FranchisePlan> candidates(String tenantId, String applicationCode, String countryCode, java.util.Collection<String> locationIds,
                                   com.railcab.franchise.domain.location.LocationType scopeType);
}
