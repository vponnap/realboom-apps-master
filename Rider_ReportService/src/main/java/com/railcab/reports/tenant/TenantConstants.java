package com.railcab.reports.tenant;

/**
 * Names used by the organization (tenant) separation.
 *
 * <p>The owning organization is stored as {@code ownerTenantId} (Mongo field) or {@code owner_tenant_id}
 * (relational column). It is deliberately not called {@code tenantId}: several original documents (report specifications,
 * templates, system configurations, merchant directory entries) already have a {@code tenantId} that names the
 * <em>business</em> tenant (the payment-service-provider id) inside the reported data, and that field keeps its meaning.
 */
public final class TenantConstants {

    /** Document field holding the platform organization that owns the record. */
    public static final String FIELD_OWNER_TENANT_ID = "ownerTenantId";
    /** Relational column holding the platform organization that owns the record. */
    public static final String COLUMN_OWNER_TENANT_ID = "owner_tenant_id";

    private TenantConstants() {
    }
}
