package com.railcab.franchise.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** A phone number is kept in one form however it was typed, and never invented from a text that is not a number. */
class PhoneTextTest {

    @Test
    void aTenDigitNumberGetsTheDefaultCallingCode() {
        assertThat(PhoneText.toE164("9000055109", "91")).isEqualTo("+919000055109");
        assertThat(PhoneText.toE164("  90000 55109 ", "91")).isEqualTo("+919000055109");
        assertThat(PhoneText.toE164("(900) 005-5109", "91")).isEqualTo("+919000055109");
    }

    @Test
    void aNumberThatAlreadyHasItsCodeKeepsIt() {
        assertThat(PhoneText.toE164("+919000055107", "91")).isEqualTo("+919000055107");
        assertThat(PhoneText.toE164("+91 90000 55107", "91")).isEqualTo("+919000055107");
        assertThat(PhoneText.toE164("+971 50 123 4567", "91")).isEqualTo("+971501234567");
        assertThat(PhoneText.toE164("919000055107", "91")).isEqualTo("+919000055107");
    }

    @Test
    void anInternationalPrefixOfTwoZerosBecomesAPlus() {
        assertThat(PhoneText.toE164("00919000055107", "91")).isEqualTo("+919000055107");
        assertThat(PhoneText.toE164("0097150123 4567", "91")).isEqualTo("+971501234567");
    }

    @Test
    void theSameNumberTypedInDifferentWaysIsStoredAlike() {
        assertThat(PhoneText.toE164("9000055109", "91")).isEqualTo(PhoneText.toE164("+91 9000055109", "91"))
                .isEqualTo(PhoneText.toE164("0091-9000055109", "91")).isEqualTo(PhoneText.toE164("919000055109", "91"));
    }

    @Test
    void aNullOrBlankTextIsNoNumber() {
        assertThat(PhoneText.toE164(null, "91")).isNull();
        assertThat(PhoneText.toE164("", "91")).isNull();
        assertThat(PhoneText.toE164("   ", "91")).isNull();
    }

    @Test
    void aTextWhoseShapeIsNotRecognisedIsReturnedAsTypedForTheLoginServiceToJudge() {
        assertThat(PhoneText.toE164(" 12345 ", "91")).isEqualTo("12345");
        assertThat(PhoneText.toE164("call me", "91")).isEqualTo("call me");
        assertThat(PhoneText.toE164("123456789012345", "91")).isEqualTo("123456789012345");
    }
}
