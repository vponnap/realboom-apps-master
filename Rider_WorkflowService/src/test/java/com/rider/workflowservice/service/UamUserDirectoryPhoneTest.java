package com.rider.workflowservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class UamUserDirectoryPhoneTest {

    @Test
    void numberIsBuiltInE164FromItsOwnCountryCode() {
        assertEquals("+919876543210", UamUserDirectory.e164Mobile(new UamUserDirectory.Phone("+91", "9876543210")));
        assertEquals("+919876543210", UamUserDirectory.e164Mobile(new UamUserDirectory.Phone("91", "98765 43210")));
        assertEquals("+14155552671", UamUserDirectory.e164Mobile(new UamUserDirectory.Phone("+1", "4155552671")));
        assertEquals("+971501234567", UamUserDirectory.e164Mobile(new UamUserDirectory.Phone("+971", "501234567")));
    }

    @Test
    void bareLegacyNumberIsReadAsDefaultRegion() {
        assertEquals("+919876543210", UamUserDirectory.e164Mobile(new UamUserDirectory.Phone(null, "9876543210")));
    }

    @Test
    void missingOrInvalidNumbersGiveNull() {
        assertNull(UamUserDirectory.e164Mobile(null));
        assertNull(UamUserDirectory.e164Mobile(new UamUserDirectory.Phone("+91", null)));
        assertNull(UamUserDirectory.e164Mobile(new UamUserDirectory.Phone("+91", "12345")));
    }
}
