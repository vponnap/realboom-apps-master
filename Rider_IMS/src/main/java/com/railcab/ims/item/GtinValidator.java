package com.railcab.ims.item;

/**
 * FR-ITM-003: "Validate GTIN check digits on entry." Pure GS1 mod-10 check-digit validation for
 * GTIN-8/12/13/14 (all are validated the same way once right-padded to 14 digits). This is the one
 * piece of FR-ITM-002/003 ("hold multiple identifiers per item... validate GTIN check digits")
 * implemented in this phase — full multi-identifier storage (GTIN/supplier part/customer part/
 * legacy code, each typed and site/partner-scoped) is not built; {@code Item} still carries only
 * its own {@code sku}, not a separate identifiers collection.
 */
public final class GtinValidator {

    private GtinValidator() {
    }

    public static boolean isValid(String gtin) {
        if (gtin == null || !gtin.matches("\\d{8}|\\d{12}|\\d{13}|\\d{14}")) {
            return false;
        }
        String padded = "0".repeat(14 - gtin.length()) + gtin;
        int sum = 0;
        for (int i = 0; i < 13; i++) {
            int digit = padded.charAt(i) - '0';
            sum += (i % 2 == 0) ? digit * 3 : digit;
        }
        int expectedCheckDigit = (10 - (sum % 10)) % 10;
        int actualCheckDigit = padded.charAt(13) - '0';
        return expectedCheckDigit == actualCheckDigit;
    }
}
