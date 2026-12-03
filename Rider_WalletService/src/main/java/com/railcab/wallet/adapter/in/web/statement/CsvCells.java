package com.railcab.wallet.adapter.in.web.statement;

/**
 * Escaping of CSV cells. A text cell that a spreadsheet could read as a formula (it starts with {@code =}, {@code +},
 * {@code -}, {@code @}, a tab or a carriage return) is prefixed with a single quote, so opening the file never runs
 * anything; cells with a comma, quote or line break are quoted with embedded quotes doubled (RFC 4180).
 */
final class CsvCells {

    private static final String FORMULA_STARTS = "=+-@\t\r";

    private CsvCells() {
    }

    /**
     * @param value text, may be null
     * @return the cell for a text column: neutralised against formula injection, then quoted if needed
     */
    static String text(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String safe = FORMULA_STARTS.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return quote(safe);
    }

    /**
     * @param value a plain decimal such as {@code -12.50} or {@code 100.00}, or null
     * @return the cell for a numeric column: written as is (a leading minus is a number here, not a formula)
     */
    static String number(String value) {
        return value == null ? "" : value;
    }

    private static String quote(String value) {
        boolean needs = value.indexOf(',') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        return needs ? '"' + value.replace("\"", "\"\"") + '"' : value;
    }
}
