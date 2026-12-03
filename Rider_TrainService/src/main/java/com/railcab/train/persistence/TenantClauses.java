package com.railcab.train.persistence;

/**
 * JPQL fragments that limit an entity alias to the rows the current caller may read (see
 * {@code com.railcab.train.security.TenantAccess}). They are evaluated per call through Spring Data's SpEL support,
 * so the repository method signatures do not change: an unlimited caller matches everything, otherwise a row must
 * belong to the caller's organization or to none.
 */
public final class TenantClauses {

    private static final String UNRESTRICTED = ":#{T(com.railcab.train.security.TenantAccess).unrestricted()}";
    private static final String TENANT = ":#{T(com.railcab.train.security.TenantAccess).tenantId()}";

    /** For queries over an entity aliased {@code t}. */
    public static final String T = "(" + UNRESTRICTED + " = true or t.tenantId is null or t.tenantId = " + TENANT + ")";
    /** For queries over an entity aliased {@code a}. */
    public static final String A = "(" + UNRESTRICTED + " = true or a.tenantId is null or a.tenantId = " + TENANT + ")";
    /** For queries over an entity aliased {@code c}. */
    public static final String C = "(" + UNRESTRICTED + " = true or c.tenantId is null or c.tenantId = " + TENANT + ")";

    private TenantClauses() {
    }
}
