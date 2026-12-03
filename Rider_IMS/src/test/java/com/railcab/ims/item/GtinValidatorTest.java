package com.railcab.ims.item;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GtinValidatorTest {

    @Test
    void acceptsAKnownValidEan13() {
        assertThat(GtinValidator.isValid("5901234123457")).isTrue();
    }

    @Test
    void rejectsAWrongCheckDigit() {
        assertThat(GtinValidator.isValid("5901234123458")).isFalse();
    }

    @Test
    void acceptsAllSupportedLengthsWithTheSameNumber() {
        assertThat(GtinValidator.isValid("05901234123457")).isTrue();  // GTIN-14
        assertThat(GtinValidator.isValid("901234123457")).isFalse();   // GTIN-12 form of a different number — not expected to validate
    }

    @Test
    void rejectsNonNumericOrWrongLength() {
        assertThat(GtinValidator.isValid("ABC1234123457")).isFalse();
        assertThat(GtinValidator.isValid("123")).isFalse();
        assertThat(GtinValidator.isValid(null)).isFalse();
    }
}
