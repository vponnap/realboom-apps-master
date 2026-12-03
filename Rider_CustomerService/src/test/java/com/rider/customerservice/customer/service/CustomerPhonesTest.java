package com.rider.customerservice.customer.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class CustomerPhonesTest {

    @Test
    void canonicalWritesE164ForAnyCountry() {
        assertEquals("+919876543210", CustomerPhones.canonical("9876543210"));
        assertEquals("+919876543210", CustomerPhones.canonical("+91-9876543210"));
        assertEquals("+12025550123", CustomerPhones.canonical("+1 (202) 555-0123"));
        assertEquals("+971501234567", CustomerPhones.canonical("+971501234567"));
        assertEquals("garbage", CustomerPhones.canonical(" garbage "));
        assertNull(CustomerPhones.canonical("  "));
        assertNull(CustomerPhones.canonical(null));
    }

    @Test
    void sameNumberIgnoresTheWrittenForm() {
        assertTrue(CustomerPhones.sameNumber("9876543210", "+91-9876543210"));
        assertTrue(CustomerPhones.sameNumber("+971501234567", "+971 50 123 4567"));
        assertFalse(CustomerPhones.sameNumber("+12025550123", "+919876543210"));
        assertFalse(CustomerPhones.sameNumber("garbage", "garbage"));
        assertFalse(CustomerPhones.sameNumber(null, "9876543210"));
    }

    @Test
    void heldInAnyFormFindsLegacyBareRows() {
        Set<String> held = Set.of("9876543210", "+971501234567");
        assertTrue(CustomerPhones.heldInAnyForm("+919876543210", held::contains));
        assertTrue(CustomerPhones.heldInAnyForm("9876543210", held::contains));
        assertTrue(CustomerPhones.heldInAnyForm("+971501234567", held::contains));
        assertFalse(CustomerPhones.heldInAnyForm("+12025550123", held::contains));
        assertFalse(CustomerPhones.heldInAnyForm("garbage", held::contains));
    }

    @Test
    void otherCountryNumberDoesNotCollideWithABareIndianRow() {
        // +1 917 555 0123 has the same national digits as a valid bare Indian mobile; they are different numbers.
        Set<String> held = Set.of("9175550123");
        assertFalse(CustomerPhones.heldInAnyForm("+19175550123", held::contains));
    }
}
