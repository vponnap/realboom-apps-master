package com.railcab.wallet.adapter.in.web.statement;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvCellsTest {

    @Test
    void formulaStartsArePrefixedAndSpecialCharactersQuoted() {
        for (String s : new String[]{"=1+1", "+1", "-1", "@x", "\tx", "\rx"}) {
            assertThat(CsvCells.text(s)).contains("'" + s).doesNotStartWith("=");
        }
        assertThat(CsvCells.text("a,\"b\"")).isEqualTo("\"a,\"\"b\"\"\"");
        assertThat(CsvCells.text(null)).isEmpty();
        assertThat(CsvCells.number("-5.00")).isEqualTo("-5.00");
    }
}
