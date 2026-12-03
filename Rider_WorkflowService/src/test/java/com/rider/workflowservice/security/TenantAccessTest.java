package com.rider.workflowservice.security;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which organization's records a caller reaches, and which organization a new record is stamped with. */
class TenantAccessTest {

    private static final AuthPrincipal ORG_A = new AuthPrincipal("a", "ADMIN", List.of("ADMIN"), null, false, "org-a");
    private static final AuthPrincipal NO_ORG = new AuthPrincipal("n", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, List.of());
    private static final AuthPrincipal SERVICE_IN_A = new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, List.of(), null, false, "org-a");

    @Test
    void aCallerWithAnOrganizationSeesItsOwnAndLegacyRecordsOnly() {
        assertTrue(TenantAccess.canSee(ORG_A, "org-a"));
        assertFalse(TenantAccess.canSee(ORG_A, "org-b"));
        assertTrue(TenantAccess.canSee(ORG_A, null), "a record from before organizations stays visible");
        assertTrue(TenantAccess.canSee(ORG_A, " "));
    }

    @Test
    void aUserWithoutAnOrganizationSeesOnlyRecordsWithNone() {
        assertTrue(TenantAccess.canSee(NO_ORG, null));
        assertFalse(TenantAccess.canSee(NO_ORG, "org-a"));
        assertFalse(TenantAccess.scopeOf(NO_ORG).unrestricted());
    }

    @Test
    void aServiceWithoutAnOrganizationAndWorkWithNoCallerAreUnrestricted() {
        assertTrue(TenantAccess.canSee(SERVICE, "org-a"));
        assertTrue(TenantAccess.canSee(null, "org-b"));
        assertTrue(TenantAccess.scopeOf(null).unrestricted());
    }

    @Test
    void aServiceActingInAnOrganizationIsLimitedToIt() {
        assertTrue(TenantAccess.canSee(SERVICE_IN_A, "org-a"));
        assertFalse(TenantAccess.canSee(SERVICE_IN_A, "org-b"));
        assertEquals("org-a", TenantAccess.stamp(SERVICE_IN_A));
    }

    @Test
    void newRecordsAreStampedWithTheCallersOrganization() {
        assertEquals("org-a", TenantAccess.stamp(ORG_A));
        assertNull(TenantAccess.stamp(NO_ORG));
        assertNull(TenantAccess.stamp(SERVICE));
        assertNull(TenantAccess.stamp(null));
    }

    @Test
    void aPersonCannotNameAnOrganizationButAServiceCan() {
        assertEquals("org-a", TenantAccess.resolve(ORG_A, "org-b"), "the session's organization wins over the request");
        assertNull(TenantAccess.resolve(NO_ORG, "org-b"), "a user without an organization cannot pick one");
        assertEquals("org-b", TenantAccess.resolve(SERVICE, " org-b "));
        assertEquals("org-b", TenantAccess.resolve(null, "org-b"));
        assertNull(TenantAccess.resolve(SERVICE, " "));
    }
}
