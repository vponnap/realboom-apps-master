package com.railcab.searchsync.domain.job;

/** How the documents of a model belong to organizations; decides what {@code ownerKey} carries. */
public enum Ownership {
    /** Every row belongs to one organization; {@code ownerKey} is its id (SearchAPI scoping OWN). */
    TENANT,
    /** As TENANT, and a row without an organization is shared with everyone (SearchAPI OWN_OR_SHARED). */
    TENANT_OR_SHARED,
    /** A per-owner partition key that is not an organization (for example a matrimony profile's user id). */
    OWNER,
    /** Explicit marker: not organization data; no {@code ownerKey} is written. */
    SYSTEM;

    /** Whether documents of this ownership carry an {@code ownerKey}. */
    public boolean carriesOwnerKey() {
        return this != SYSTEM;
    }

    /** Whether the owner column is an organization id (as opposed to a per-user key). */
    public boolean isOrganization() {
        return this == TENANT || this == TENANT_OR_SHARED;
    }
}
