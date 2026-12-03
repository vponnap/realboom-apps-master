package com.railcab.reports.tenant;

/**
 * Thrown when organization-owned data is touched while no organization is bound to the thread. It is a programming or
 * configuration error (or a request without {@code X-Tenant-Id}), never something to recover from by falling back to a
 * default organization.
 */
public class TenantRequiredException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TenantRequiredException() {
        super("No organization is bound to this request (X-Tenant-Id is required).");
    }
}
