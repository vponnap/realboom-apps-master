package com.rider.dispatchservice.driver.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumberVariantsTest {

    @Test
    void tenDigitNumberExpandsToAllIndianSpellings() {
        assertThat(PhoneNumberVariants.of(" 9876543210 "))
                .containsExactly("9876543210", "+919876543210", "919876543210", "09876543210");
    }

    @Test
    void plus91AndFormattingAreStripped() {
        assertThat(PhoneNumberVariants.of("+91 98765-43210"))
                .containsExactly("+91 98765-43210", "9876543210", "+919876543210", "919876543210",
                        "09876543210");
        assertThat(PhoneNumberVariants.of("09876543210")).contains("9876543210", "+919876543210");
    }

    @Test
    void otherCountryGetsE164AndDigitsButNotTheBareNationalNumber() {
        assertThat(PhoneNumberVariants.of("+971501234567"))
                .containsExactly("+971501234567", "971501234567");
        // +1 917 555 0123 has the same national digits as a valid bare Indian mobile: never match that row.
        assertThat(PhoneNumberVariants.of("+1 917 555 0123"))
                .containsExactly("+1 917 555 0123", "+19175550123", "19175550123")
                .doesNotContain("9175550123");
    }

    @Test
    void unrecognisedNumbersOnlyMatchVerbatimAndDigits() {
        assertThat(PhoneNumberVariants.of("+1 (555) 1234")).containsExactly("+1 (555) 1234", "15551234");
        assertThat(PhoneNumberVariants.of("garbage")).containsExactly("garbage");
        assertThat(PhoneNumberVariants.of("  ")).isEmpty();
        assertThat(PhoneNumberVariants.of(null)).isEmpty();
    }
}
