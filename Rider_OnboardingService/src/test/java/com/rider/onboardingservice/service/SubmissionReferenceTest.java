package com.rider.onboardingservice.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SubmissionReferenceTest {

    @Test
    void theReferenceIsTypePrefixYearAndAPaddedNumber() {
        assertEquals("DRV-2026-000042", SubmissionReference.format("DRIVER", 2026, 42));
        assertEquals("CUS-2026-000001", SubmissionReference.format("customer", 2026, 1));
        assertEquals("DRV-2027-1234567", SubmissionReference.format("DRIVER", 2027, 1_234_567));
    }

    @Test
    void anotherTypeUsesItsFirstThreeLetters() {
        assertEquals("VEN-2026-000007", SubmissionReference.format("VENDOR", 2026, 7));
        assertEquals("AB-2026-000007", SubmissionReference.format("ab", 2026, 7));
        assertEquals("SUB-2026-000007", SubmissionReference.format(null, 2026, 7));
    }
}
