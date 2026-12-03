package com.rider.onboardingservice.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Organization rules: own organization plus legacy, other organizations hidden, internal callers unlimited. */
class TenantAccessTest {

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void callerIs(String attribute, AuthPrincipal principal) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(attribute, principal);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    void callerWithOrganizationSeesOwnAndLegacyButNotOthers() {
        callerIs(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("a1", "ADMIN", "org-a"));

        assertTrue(TenantAccess.canSee("org-a"));
        assertTrue(TenantAccess.canSee(null));
        assertFalse(TenantAccess.canSee("org-b"));
        assertEquals("org-a", TenantAccess.stamp());
    }

    @Test
    void userWithoutOrganizationSeesOnlyLegacyRecords() {
        callerIs(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("a1", "ADMIN"));

        assertTrue(TenantAccess.canSee(null));
        assertFalse(TenantAccess.canSee("org-a"));
        assertNull(TenantAccess.stamp());
        assertFalse(TenantAccess.scope().unrestricted());
    }

    @Test
    void serviceCallerWithoutOrganizationIsNotLimitedAndStoresNull() {
        callerIs(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("workflow", "SERVICE"));

        assertTrue(TenantAccess.canSee("org-a"));
        assertTrue(TenantAccess.canSee(null));
        assertNull(TenantAccess.stamp());
    }

    @Test
    void serviceCallerActingForAnOrganizationIsLimitedToIt() {
        callerIs(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("workflow", "SERVICE", "org-a"));

        assertTrue(TenantAccess.canSee("org-a"));
        assertFalse(TenantAccess.canSee("org-b"));
        assertEquals("org-a", TenantAccess.stamp());
    }

    @Test
    void noCallerAtAllIsNotLimited() {
        assertTrue(TenantAccess.canSee("org-a"));
        assertNull(TenantAccess.stamp());
        assertTrue(TenantAccess.scope().unrestricted());
    }

    @Test
    void requestWithoutAnyPrincipalIsNotLimited() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        assertTrue(TenantAccess.scope().unrestricted());
    }
}
