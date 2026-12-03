package com.railcab.gateway.auth.provider;

/**
 * What a verified token says about the caller beyond who they are and what roles they hold; carried as the details of
 * the {@code Authentication} so the filter can forward it as headers.
 *
 * @param tenantId the organization of the caller's session (the token's {@code tenantId} claim)
 * @param orgWide  true when the token carries {@code orgWide}: the caller may look across organizations
 */
public record CallerDetails(String tenantId, boolean orgWide) {

    public CallerDetails(String tenantId) {
        this(tenantId, false);
    }
}
