package com.railcab.wallet.adapter.out.uam;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ContactMaskingTest {

    @Test
    void phoneKeepsOnlyLastFourDigits() {
        assertEquals("********3210", ContactMasking.phone("+91 98765 43210"));
        assertEquals("****", ContactMasking.phone("1234"));
        assertEquals("**", ContactMasking.phone("12"));
        assertNull(ContactMasking.phone(null));
        assertNull(ContactMasking.phone("  "));
    }

    @Test
    void emailKeepsFirstCharAndDomain() {
        assertEquals("a***@example.com", ContactMasking.email("asha@example.com"));
        assertEquals("***", ContactMasking.email("@example.com"));
        assertEquals("***", ContactMasking.email("no-at-sign"));
        assertNull(ContactMasking.email(null));
        assertNull(ContactMasking.email(""));
    }

    @Test
    void queryIsMaskedAsEmailOrPhone() {
        assertEquals("a***@x.io", ContactMasking.query("amy@x.io"));
        assertEquals("******7890", ContactMasking.query("1234567890"));
        assertNull(ContactMasking.query(null));
    }
}
