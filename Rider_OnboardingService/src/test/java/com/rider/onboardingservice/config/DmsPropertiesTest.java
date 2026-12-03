package com.rider.onboardingservice.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The organization an applicant's upload is filed under always has a value: DMS refuses an upload without one. */
class DmsPropertiesTest {

    @Test
    void keepsAConfiguredOrganizationAndTrimsIt() {
        assertEquals("org-42", new DmsProperties("  org-42 ").defaultTenantId());
    }

    @Test
    void aBlankOrMissingValueFallsBackToTheDefaultOrganization() {
        assertEquals("default", new DmsProperties("").defaultTenantId());
        assertEquals("default", new DmsProperties("   ").defaultTenantId());
        assertEquals("default", new DmsProperties(null).defaultTenantId());
    }
}
