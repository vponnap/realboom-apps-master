package com.railcab.train.search;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** IRCTC amounts are read exactly, never through a double. */
class JsonFieldsAmountTest {

    @Test
    void readsNumbersAndNumericStringsExactly_absentIsNull_garbageIsZero() {
        var node = SearchTestSupport.json("""
                {"n": 1250.55, "i": 1000, "s": " 99.10 ", "bad": "n/a", "nul": null}""");

        assertThat(JsonFields.amount(node, "n")).isEqualByComparingTo("1250.55");
        assertThat(JsonFields.amount(node, "i")).isEqualByComparingTo("1000");
        assertThat(JsonFields.amount(node, "s")).isEqualByComparingTo("99.10");
        assertThat(JsonFields.amount(node, "bad")).isZero();
        assertThat(JsonFields.amount(node, "nul")).isNull();
        assertThat(JsonFields.amount(node, "missing")).isNull();
        assertThat(JsonFields.amount(null, "n")).isNull();
    }
}
