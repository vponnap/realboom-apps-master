package com.railcab.franchise.domain.packages;

import java.util.Optional;

import com.railcab.franchise.domain.Paging;

/** Port to the package templates of an organization; every call is limited to that organization. */
public interface PackageTemplateStore {

    /** Which templates to list: every part is optional. {@code q} matches the name, ignoring case. */
    record Filter(String applicationCode, Boolean active, String q) {
    }

    /**
     * Saves a new template with its lines.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when the organization already has a template of this name
     */
    PackageTemplate insert(PackageTemplate template, String actorUserId);

    Optional<PackageTemplate> find(String tenantId, String id);

    /**
     * Replaces a template and its lines if it still has the version the caller saw.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) for an unknown template, (CONFLICT) when it was changed
     *         meanwhile or the new name is taken
     */
    PackageTemplate update(PackageTemplate template, long expectedVersion);

    /** A page of templates, by name. */
    Paging.Result<PackageTemplate> list(String tenantId, Filter filter, Paging.Query page);
}
