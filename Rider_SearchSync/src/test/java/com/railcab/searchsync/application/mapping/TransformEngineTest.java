package com.railcab.searchsync.application.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.job.Transform;
import com.railcab.searchsync.domain.rules.ValueTransformer;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The transforms, including the ports of RPhoneNumber.getConcatString and RName.getFullName. */
class TransformEngineTest {

    private final TransformEngine engine = new TransformEngine(Map.of("upper-first", new ValueTransformer() {
        @Override
        public String name() {
            return "upper-first";
        }

        @Override
        public Object transform(List<Object> values) {
            return values.get(0) == null ? null : String.valueOf(values.get(0)).toUpperCase();
        }
    }));

    private Object apply(Transform transform, Object... values) {
        return engine.apply(FieldMapping.of("text1", transform, "a", "b", "c"), java.util.Arrays.asList(values));
    }

    @Test
    void copyKeepsNumbersAndTextualisesBooleansLikeToString() {
        assertThat(apply(Transform.COPY, "abc")).isEqualTo("abc");
        assertThat(apply(Transform.COPY, 5L)).isEqualTo(5L);
        assertThat(apply(Transform.COPY, true)).isEqualTo("true");
        assertThat(apply(Transform.COPY, (Object) null)).isNull();
        assertThat(apply(Transform.TO_STRING, new BigDecimal("12.50"))).isEqualTo("12.50");
    }

    @Test
    void caseAndTrim() {
        assertThat(apply(Transform.LOWERCASE, "AbC")).isEqualTo("abc");
        assertThat(apply(Transform.UPPERCASE, "AbC")).isEqualTo("ABC");
        assertThat(apply(Transform.TRIM, "  x ")).isEqualTo("x");
        assertThat(apply(Transform.TRIM, "   ")).isNull();
    }

    @Test
    void concatSkipsNullsAndUsesTheSeparator() {
        FieldMapping m = new FieldMapping("text1", List.of("a", "b", "c"), Transform.CONCAT, "-", null, 0, null, null);
        assertThat(engine.apply(m, java.util.Arrays.asList("x", null, "z"))).isEqualTo("x-z");
        assertThat(engine.apply(m, java.util.Arrays.asList(null, null, null))).isNull();
    }

    @Test
    void phoneDigitsMatchesRPhoneNumberConcatString() {
        assertThat(apply(Transform.PHONE_DIGITS, "+91", "98765 43210")).isEqualTo("919876543210");
        assertThat(apply(Transform.PHONE_DIGITS, null, "98765-43210")).isEqualTo("9876543210");
        assertThat(apply(Transform.PHONE_DIGITS, "+91", null)).isEqualTo("91");
        assertThat(apply(Transform.PHONE_DIGITS, null, null)).isNull();
        assertThat(apply(Transform.PHONE_DIGITS, null, "abc")).isEqualTo("");
    }

    @Test
    void fullNameMatchesRNameGetFullName() {
        assertThat(apply(Transform.FULL_NAME, "Asha", "K", "Rao")).isEqualTo("Asha K Rao");
        assertThat(apply(Transform.FULL_NAME, "Asha", null, "Rao")).isEqualTo("Asha Rao");
        assertThat(apply(Transform.FULL_NAME, "Asha", "", "Rao")).isEqualTo("Asha Rao");
        assertThat(apply(Transform.FULL_NAME, "Asha", null, null)).isEqualTo("Asha ");
        assertThat(apply(Transform.FULL_NAME, null, null, "Rao")).isEqualTo("Rao");
        assertThat(apply(Transform.FULL_NAME, null, null, null)).isNull();
    }

    @Test
    void joinAndFirst() {
        assertThat(apply(Transform.JOIN, List.of("A", "B"))).isEqualTo("A,B");
        assertThat(apply(Transform.JOIN, List.of())).isNull();
        assertThat(apply(Transform.JOIN, "A,B")).isEqualTo("A,B");
        assertThat(apply(Transform.FIRST, List.of("p1", "p2"))).isEqualTo("p1");
        assertThat(apply(Transform.FIRST, List.of())).isNull();
    }

    @Test
    void datesBecomeIsoInstantStrings() {
        Instant instant = Instant.parse("2026-03-04T05:06:07.123Z");
        assertThat(apply(Transform.TO_INSTANT, instant)).isEqualTo("2026-03-04T05:06:07.123Z");
        assertThat(apply(Transform.TO_INSTANT, Date.from(instant))).isEqualTo("2026-03-04T05:06:07.123Z");
        assertThat(apply(Transform.TO_INSTANT, LocalDateTime.parse("2026-03-04T05:06:07"))).isEqualTo("2026-03-04T05:06:07Z");
        assertThat(apply(Transform.TO_INSTANT, "2026-03-04T05:06:07Z")).isEqualTo("2026-03-04T05:06:07Z");
        FieldMapping inKolkata = new FieldMapping("date1", List.of("a"), Transform.TO_INSTANT, null, "Asia/Kolkata", 0, null, null);
        assertThat(engine.apply(inKolkata, List.of(LocalDateTime.parse("2026-03-04T05:30:00")))).isEqualTo("2026-03-04T00:00:00Z");
        assertThat(apply(Transform.TO_INSTANT, "")).isNull();
        assertThatThrownBy(() -> apply(Transform.TO_INSTANT, "not a date")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void startOfDayUtcPortsTheMatrimonyDateOfBirthRule() {
        assertThat(apply(Transform.START_OF_DAY_UTC, LocalDate.parse("1994-05-17"))).isEqualTo("1994-05-17T00:00:00Z");
        Instant midnightIst = Instant.parse("1994-05-16T18:30:00Z");
        FieldMapping ist = new FieldMapping("date1", List.of("a"), Transform.START_OF_DAY_UTC, null, "Asia/Kolkata", 0, null, null);
        assertThat(engine.apply(ist, List.of(Date.from(midnightIst)))).isEqualTo("1994-05-17T00:00:00Z");
    }

    @Test
    void maskKeepsTheLastCharacters() {
        FieldMapping m = new FieldMapping("text1", List.of("a"), Transform.MASK, null, null, 4, null, null);
        assertThat(engine.apply(m, List.of("1234567890"))).isEqualTo("******7890");
        assertThat(engine.apply(m, List.of("12"))).isEqualTo("12");
    }

    @Test
    void defaultsApplyToNullAndBlankResultsOnly() {
        FieldMapping m = new FieldMapping("text1", List.of("a"), Transform.COPY, null, null, 0, null, "n/a");
        assertThat(engine.apply(m, java.util.Arrays.asList((Object) null))).isEqualTo("n/a");
        assertThat(engine.apply(m, List.of(" "))).isEqualTo("n/a");
        assertThat(engine.apply(m, List.of("x"))).isEqualTo("x");
        FieldMapping constant = new FieldMapping("text2", List.of(), Transform.CONSTANT, null, null, 0, null, "FIXED");
        assertThat(engine.apply(constant, List.of())).isEqualTo("FIXED");
    }

    @Test
    void customTransformersAreResolvedByName() {
        FieldMapping m = new FieldMapping("text1", List.of("a"), Transform.CUSTOM, null, null, 0, "upper-first", null);
        assertThat(engine.apply(m, List.of("abc"))).isEqualTo("ABC");
        FieldMapping missing = new FieldMapping("text1", List.of("a"), Transform.CUSTOM, null, null, 0, "nope", null);
        assertThatThrownBy(() -> engine.apply(missing, List.of("abc"))).isInstanceOf(InvalidJobException.class);
    }
}
