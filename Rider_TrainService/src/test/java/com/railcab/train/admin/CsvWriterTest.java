package com.railcab.train.admin;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvWriterTest {

    @Test
    void textCellsThatCouldBeFormulasGetALeadingQuote() {
        assertThat(CsvWriter.escape("=SUM(A1:A9)")).isEqualTo("'=SUM(A1:A9)");
        assertThat(CsvWriter.escape("+919999999999")).isEqualTo("'+919999999999");
        assertThat(CsvWriter.escape("-1+1")).isEqualTo("'-1+1");
        assertThat(CsvWriter.escape("@cmd")).isEqualTo("'@cmd");
        assertThat(CsvWriter.escape("\tTAB")).isEqualTo("'\tTAB");
    }

    @Test
    void formulaTextThatAlsoNeedsQuotingIsPrefixedThenQuoted() {
        assertThat(CsvWriter.escape("=HYPERLINK(\"http://x\",\"y\")")).isEqualTo("\"'=HYPERLINK(\"\"http://x\"\",\"\"y\"\")\"");
    }

    @Test
    void numbersAreNotPrefixedEvenWhenNegative() {
        assertThat(CsvWriter.escape(-5)).isEqualTo("-5");
        assertThat(CsvWriter.escape(new BigDecimal("-12.50"))).isEqualTo("-12.50");
        assertThat(CsvWriter.escape(new BigDecimal("1E+3"))).isEqualTo("1000");
    }

    @Test
    void ordinaryCellsPassThroughAndSpecialCharactersAreQuoted() {
        assertThat(CsvWriter.escape(null)).isEmpty();
        assertThat(CsvWriter.escape("Rajdhani Exp")).isEqualTo("Rajdhani Exp");
        assertThat(CsvWriter.escape("a,b")).isEqualTo("\"a,b\"");
        assertThat(CsvWriter.escape("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(CsvWriter.escape("line1\nline2")).isEqualTo("\"line1\nline2\"");
    }

    @Test
    void writesHeaderAndRowsWithCrLf() {
        byte[] bytes = CsvWriter.toBytes(List.of("Name", "Amount"),
                List.of(Arrays.<Object>asList("=evil()", new BigDecimal("10.00")), Arrays.<Object>asList("ok", 3)));

        assertThat(new String(bytes, StandardCharsets.UTF_8))
                .isEqualTo("Name,Amount\r\n'=evil(),10.00\r\nok,3\r\n");
    }
}
