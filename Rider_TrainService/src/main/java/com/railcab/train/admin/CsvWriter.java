package com.railcab.train.admin;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Minimal RFC 4180 CSV writer with CSV-injection protection: a text cell that starts with {@code =},
 * {@code +}, {@code -}, {@code @}, a tab or a carriage return is prefixed with a single quote so a
 * spreadsheet never evaluates it as a formula. Numeric cells are written as they are.
 */
public final class CsvWriter {

    private static final String FORMULA_TRIGGERS = "=+-@\t\r";
    private static final String LINE_END = "\r\n";

    private CsvWriter() {
    }

    /**
     * Formats one cell.
     *
     * @param value the cell value, may be null
     * @return the safe CSV text of the cell
     */
    public static String escape(Object value) {
        if (value == null) {
            return "";
        }
        String text = value instanceof BigDecimal decimal ? decimal.toPlainString() : value.toString();
        if (!(value instanceof Number) && !text.isEmpty() && FORMULA_TRIGGERS.indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        boolean needsQuotes = text.indexOf(',') >= 0 || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0;
        return needsQuotes ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }

    /**
     * Streams a table as UTF-8 CSV and flushes (the stream is not closed).
     *
     * @param out     destination
     * @param headers column titles
     * @param rows    rows of cells, one list per row
     */
    public static void write(OutputStream out, List<String> headers, List<? extends List<?>> rows) {
        try {
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
            writeLine(writer, headers);
            for (List<?> row : rows) {
                writeLine(writer, row);
            }
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write CSV", e);
        }
    }

    /**
     * Builds a small table in memory.
     *
     * @param headers column titles
     * @param rows    rows of cells
     * @return the UTF-8 bytes
     */
    public static byte[] toBytes(List<String> headers, List<? extends List<?>> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out, headers, rows);
        return out.toByteArray();
    }

    private static void writeLine(BufferedWriter writer, List<?> cells) throws IOException {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(escape(cells.get(i)));
        }
        writer.write(LINE_END);
    }
}
