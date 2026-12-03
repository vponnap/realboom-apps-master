package com.railcab.reports.datasources.mysql.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

class MySqlQueryBuilderEngineTest {

    private final MySqlQueryBuilderEngine engine = new MySqlQueryBuilderEngine();

    private static SearchFilterRequest filter(String field, String type, String op, String value) {
        SearchFilterRequest f = new SearchFilterRequest();
        f.setFieldName(field);
        f.setFieldType(type);
        f.setOperator(op);
        f.setFieldValue(value);
        return f;
    }

    private MySqlStatement build(SearchFilterRequest... filters) {
        return engine.buildWhereClause(List.of(filters));
    }

    @Test
    void noFiltersGiveAnEmptyStatement() {
        assertThat(engine.buildWhereClause(null).isEmpty()).isTrue();
        assertThat(engine.buildWhereClause(List.of()).isEmpty()).isTrue();
    }

    @Test
    void valuesAreBoundNeverConcatenated() {
        MySqlStatement s = build(filter("name", "STRING", "EQ", "x'; DROP TABLE t;--"));

        assertThat(s.sql()).isEqualTo("WHERE (`name` = ?)");
        assertThat(s.params()).containsExactly("x'; DROP TABLE t;--");
    }

    @Test
    void identifiersAreBacktickQuotedAndInjectionInTheNameIsNeutralised() {
        MySqlStatement s = build(filter("a` OR 1=1 --", "STRING", "EQ", "v"));

        assertThat(s.sql()).isEqualTo("WHERE (`a`` OR 1=1 --` = ?)");
    }

    @Test
    void stringOperators() {
        assertThat(build(filter("c", "STRING", "NE", "v")).sql()).contains("`c` <> ?");
        assertThat(build(filter("c", "STRING", "GT", "v")).sql()).contains("> ?");
        assertThat(build(filter("c", "STRING", "GTE", "v")).sql()).contains(">= ?");
        assertThat(build(filter("c", "STRING", "LT", "v")).sql()).contains("< ?");
        assertThat(build(filter("c", "STRING", "LTE", "v")).sql()).contains("<= ?");
        assertThat(build(filter("c", "STRING", "IS_NULL", null)).sql()).isEqualTo("WHERE (`c` IS NULL)");
        assertThat(build(filter("c", "STRING", "IS_NOT_NULL", null)).sql()).isEqualTo("WHERE (`c` IS NOT NULL)");
    }

    @Test
    void likeEscapesWildcardsInTheValue() {
        MySqlStatement like = build(filter("c", "STRING", "LIKE", "50%_off"));
        MySqlStatement starts = build(filter("c", "STRING", "STARTS_WITH", "ab"));
        MySqlStatement ends = build(filter("c", "STRING", "ENDS_WITH", "yz"));

        assertThat(like.sql()).isEqualTo("WHERE (CAST(`c` AS CHAR) LIKE ?)");
        assertThat(like.params()).containsExactly("%50\\%\\_off%");
        assertThat(starts.params()).containsExactly("ab%");
        assertThat(ends.params()).containsExactly("%yz");
    }

    @Test
    void inListsBindOneParameterPerValue() {
        MySqlStatement in = build(filter("c", "STRING", "IN", "a, b ,c"));
        MySqlStatement notIn = build(filter("c", "STRING", "NOT_IN", "a,b"));

        assertThat(in.sql()).isEqualTo("WHERE (`c` IN (?,?,?))");
        assertThat(in.params()).containsExactly("a", "b", "c");
        assertThat(notIn.sql()).contains("NOT IN (?,?)");
    }

    @Test
    void numbersAreBoundAsNumbers() {
        assertThat(build(filter("n", "INTEGER", "GTE", "42")).params()).containsExactly(42L);
        assertThat(build(filter("n", "BIGINT", "LT", "9000000000")).params()).containsExactly(9_000_000_000L);
        assertThat(build(filter("n", "DECIMAL", "EQ", "12.50")).params()).containsExactly(new BigDecimal("12.50"));
        assertThat(build(filter("n", "INTEGER", "NE", "1")).sql()).contains("<> ?");
        assertThat(build(filter("n", "INTEGER", "GT", "1")).sql()).contains("> ?");
        assertThat(build(filter("n", "INTEGER", "LTE", "1")).sql()).contains("<= ?");
        assertThat(build(filter("n", "INTEGER", "LT", "1")).sql()).contains("< ?");
    }

    @Test
    void doubleEqualityUsesATolerance() {
        MySqlStatement eq = build(filter("d", "DOUBLE", "EQ", "1.5"));

        assertThat(eq.sql()).isEqualTo("WHERE (ABS(`d` - ?) < 0.0001)");
        assertThat(eq.params()).containsExactly(1.5d);
        assertThat(build(filter("d", "DOUBLE", "GT", "1.5")).sql()).contains("`d` > ?");
        assertThat(build(filter("d", "DOUBLE", "NE", "1")).sql()).contains("<> ?");
        assertThat(build(filter("d", "DOUBLE", "GTE", "1")).sql()).contains(">= ?");
        assertThat(build(filter("d", "DOUBLE", "LT", "1")).sql()).contains("< ?");
        assertThat(build(filter("d", "DOUBLE", "LTE", "1")).sql()).contains("<= ?");
    }

    @Test
    void booleans() {
        assertThat(build(filter("b", "BOOLEAN", "EQ", "true")).params()).containsExactly(true);
        assertThat(build(filter("b", "BOOLEAN", "IS_NULL", null)).sql()).contains("IS NULL");
        assertThat(build(filter("b", "BOOLEAN", "IS_NOT_NULL", null)).sql()).contains("IS NOT NULL");
    }

    @Test
    void datesUseTheDatePartAndEqualityIsADayRange() {
        MySqlStatement gt = build(filter("d", "DATE", "GT", "2025-03-04T10:00:00Z"));
        MySqlStatement eq = build(filter("d", "DATE", "EQ", "2025-03-04"));

        assertThat(gt.params()).containsExactly(LocalDate.of(2025, 3, 4));
        assertThat(eq.sql()).isEqualTo("WHERE (`d` >= ? AND `d` < ?)");
        assertThat(eq.params()).containsExactly(LocalDateTime.of(2025, 3, 4, 0, 0), LocalDateTime.of(2025, 3, 5, 0, 0));
        assertThat(build(filter("d", "DATE", "GTE", "2025-03-04")).sql()).contains(">= ?");
        assertThat(build(filter("d", "DATE", "LT", "2025-03-04")).sql()).contains("< ?");
        assertThat(build(filter("d", "DATE", "LTE", "2025-03-04")).sql()).contains("<= ?");
    }

    @Test
    void dateTimesAcceptBareDatesInstantsAndLocalValues() {
        assertThat(build(filter("t", "DATETIME", "GTE", "2025-03-04")).params())
                .containsExactly(LocalDateTime.of(2025, 3, 4, 0, 0));
        assertThat(build(filter("t", "DATETIME", "LT", "2025-03-04T10:15:30Z")).params())
                .containsExactly(LocalDateTime.of(2025, 3, 4, 10, 15, 30));
        assertThat(build(filter("t", "DATETIME", "LTE", "2025-03-04T10:15:30")).params())
                .containsExactly(LocalDateTime.of(2025, 3, 4, 10, 15, 30));
        assertThat(build(filter("t", "DATETIME", "GT", "2025-03-04T10:15:30Z")).sql()).contains("> ?");
        assertThat(build(filter("t", "DATETIME", "EQ", "2025-03-04T10:00:00")).sql()).contains(">= ? AND");
    }

    @Test
    void times() {
        assertThat(build(filter("t", "TIME", "EQ", "10:30")).params()).containsExactly(LocalTime.of(10, 30));
        assertThat(build(filter("t", "TIME", "GT", "10:30")).sql()).contains("> ?");
        assertThat(build(filter("t", "TIME", "GTE", "10:30")).sql()).contains(">= ?");
        assertThat(build(filter("t", "TIME", "LT", "10:30")).sql()).contains("< ?");
        assertThat(build(filter("t", "TIME", "LTE", "10:30")).sql()).contains("<= ?");
    }

    @Test
    void typeIsInferredFromTheValueWhenAbsent() {
        assertThat(build(filter("x", null, "EQ", "2025-01-02")).params()).hasSize(2);
        assertThat(build(filter("x", null, "EQ", "2025-01-02T01:02:03")).params()).hasSize(2);
        assertThat(build(filter("x", null, "EQ", "true")).params()).containsExactly(true);
        assertThat(build(filter("x", null, "EQ", "7")).params()).containsExactly(7L);
        assertThat(build(filter("x", null, "EQ", "7.25")).params()).containsExactly(new BigDecimal("7.25"));
        assertThat(build(filter("x", null, "EQ", "hello")).params()).containsExactly("hello");
    }

    @Test
    void operatorDefaultsAndAliases() {
        assertThat(build(filter("n", "INTEGER", null, "1")).sql()).contains("= ?");
        assertThat(build(filter("n", "INTEGER", "ge", "1")).sql()).contains(">= ?");
        assertThat(build(filter("n", "INTEGER", "le", "1")).sql()).contains("<= ?");
    }

    @Test
    void filtersAreJoinedByTheirCondition() {
        SearchFilterRequest a = filter("a", "STRING", "EQ", "1");
        SearchFilterRequest b = filter("b", "STRING", "EQ", "2");
        b.setCondition("OR");
        SearchFilterRequest c = filter("c", "STRING", "EQ", "3");

        MySqlStatement s = build(a, b, c);

        assertThat(s.sql()).isEqualTo("WHERE (`a` = ?) OR (`b` = ?) AND (`c` = ?)");
        assertThat(s.params()).containsExactly("1", "2", "3");
    }

    @Test
    void invalidAndUnbuildableFiltersAreSkipped() {
        MySqlStatement s = engine.buildWhereClause(Arrays.asList(
                null,
                filter("", "STRING", "EQ", "v"),
                filter("a", "STRING", "EQ", " "),
                filter("n", "INTEGER", "EQ", "not-a-number"),
                filter("n", "INTEGER", "LIKE", "1"),
                filter("s", "STRING", "BETWEEN", "1"),
                filter("b", "BOOLEAN", "GT", "true"),
                filter("d", "DATE", "LIKE", "2025-01-01"),
                filter("t", "DATETIME", "LIKE", "2025-01-01"),
                filter("t", "TIME", "LIKE", "10:00"),
                filter("d", "DOUBLE", "EQ", "abc"),
                filter("d", "DOUBLE", "LIKE", "1"),
                filter("x", "WEIRD", "EQ", "1"),
                filter("ok", "STRING", "EQ", "yes")));

        assertThat(s.sql()).isEqualTo("WHERE (`ok` = ?)");
        assertThat(s.params()).containsExactly("yes");
    }

    @Test
    void onlyInvalidFiltersGiveAnEmptyStatement() {
        assertThat(build(filter("a", "INTEGER", "EQ", "x")).isEmpty()).isTrue();
    }

    @Test
    void statementParamsAreCopied() {
        assertThat(new MySqlStatement("x", null).params()).isEmpty();
    }

    @Test
    void identifiers() {
        assertThat(MySqlIdentifiers.quote("my`col")).isEqualTo("`my``col`");
        assertThat(MySqlIdentifiers.quoteReference("t.col")).isEqualTo("`t`.`col`");
        assertThat(MySqlIdentifiers.qualifiedTable("db", "orders")).isEqualTo("`db`.`orders`");
        assertThat(MySqlIdentifiers.qualifiedTable(null, "orders")).isEqualTo("`orders`");
        assertThat(MySqlIdentifiers.qualifiedTable(" ", "orders")).isEqualTo("`orders`");
        assertThatThrownBy(() -> MySqlIdentifiers.quote(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MySqlIdentifiers.quote(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MySqlIdentifiers.quoteReference(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MySqlIdentifiers.quoteReference(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
