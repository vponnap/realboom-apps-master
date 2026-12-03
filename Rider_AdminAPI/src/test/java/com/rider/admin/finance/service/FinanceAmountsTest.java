package com.rider.admin.finance.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Finance amounts are BigDecimal: no paise lost to doubles, missing ones count as zero, totals are whole rupees half up. */
class FinanceAmountsTest {

    @Test
    void sumsExactlyAndSkipsMissingAmounts() {
        // 0.1 + 0.2 is 0.30000000000000004 in doubles
        assertThat(FinanceAmounts.sum(Stream.of(new BigDecimal("0.10"), null, new BigDecimal("0.20")))).isEqualByComparingTo("0.30");
        assertThat(FinanceAmounts.sum(Stream.empty())).isEqualByComparingTo("0");
    }

    @Test
    void readsStoredNumbersThroughTheirDecimalTextAndAnythingElseAsZero() {
        assertThat(FinanceAmounts.of(new BigDecimal("12.34"))).isEqualByComparingTo("12.34");
        assertThat(FinanceAmounts.of(0.1d)).isEqualByComparingTo("0.1");
        assertThat(FinanceAmounts.of(7)).isEqualByComparingTo("7");
        // Spring Data writes a BigDecimal to Mongo as its decimal text, so a numeric text reads as that amount
        assertThat(FinanceAmounts.of("12")).isEqualByComparingTo("12");
        assertThat(FinanceAmounts.of("twelve")).isEqualByComparingTo("0");
        assertThat(FinanceAmounts.of(null)).isEqualByComparingTo("0");
        assertThat(FinanceAmounts.orZero(null)).isEqualByComparingTo("0");
    }

    @Test
    void totalsAreWholeRupeesRoundedHalfUp() {
        assertThat(FinanceAmounts.rupees(new BigDecimal("1099.50"))).isEqualTo(new BigDecimal("1100"));
        assertThat(FinanceAmounts.rupees(new BigDecimal("1099.49"))).isEqualTo(new BigDecimal("1099"));
        assertThat(FinanceAmounts.rupees(null)).isEqualTo(new BigDecimal("0"));
    }
}
