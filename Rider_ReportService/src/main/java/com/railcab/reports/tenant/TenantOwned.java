package com.railcab.reports.tenant;

/**
 * Marks a persisted record that belongs to exactly one organization (tenant).
 *
 * <p>The persistence layer narrows every read, update and delete of a {@code TenantOwned} type to the organization bound
 * in {@link TenantContext} and stamps the owner on every write; callers cannot choose or change the owner. Records that are
 * platform-global (none today) must not implement it.
 */
public interface TenantOwned {

    /** The id of the organization that owns this record, or null before it is first saved. */
    String getOwnerTenantId();

    void setOwnerTenantId(String ownerTenantId);
}
