package com.railcab.wallet.application;

import java.math.BigDecimal;

/** Test shorthand: the decimal string of a command amount as the web adapter parses it (null or blank stays null). */
final class TestAmounts {

    private TestAmounts() {
    }

    static BigDecimal dec(String text) {
        return text == null || text.isBlank() ? null : new BigDecimal(text.trim());
    }
}
