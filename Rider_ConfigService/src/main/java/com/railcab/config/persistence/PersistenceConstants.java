package com.railcab.config.persistence;

/** Fixed names used by the shared JPA query helpers. */
public final class PersistenceConstants {

    private PersistenceConstants() {
    }

    /** Entity attribute holding the owning organization. */
    public static final String TENANT_ATTRIBUTE = "tenantId";
}
