package com.railcab.config.workspace.domain;

import java.util.List;
import java.util.Optional;

/**
 * Port to the storage of workspace items. Every method is limited to one organization: an item of another organization
 * is never found, listed, counted, changed or deleted. Adapters exist for PostgreSQL and MongoDB.
 */
public interface WorkspaceItemRepository {

    /** Inserts or replaces the item (matched by id and organization). */
    WorkspaceItem save(WorkspaceItem item);

    /** The item, if it exists in this organization. Whether the caller may see it is decided by {@link WorkspaceRules}. */
    Optional<WorkspaceItem> findById(String tenantId, String id);

    /** One page of the items matching the query, newest first (ties broken by id). */
    List<WorkspaceItem> search(WorkspaceQuery query, int page, int size);

    /** How many items match the query. */
    long count(WorkspaceQuery query);

    /** Deletes the item if it exists in this organization; returns whether it did. */
    boolean delete(String tenantId, String id);
}
