package com.rider.admin.shared.time;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Input matrix of the tolerant timestamp reader: every shape another service may send, in several source zones. */
class TolerantTimestampsTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    @Test
    void zAndOffsetTextAreInstantsWhateverTheSourceZone() {
        Instant expected = Instant.parse("2026-10-20T04:30:00Z");
        for (ZoneId zone : List.of(IST, UTC, NEW_YORK)) {
            assertThat(TolerantTimestamps.toInstant("2026-10-20T04:30:00Z", zone)).isEqualTo(expected);
            assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00:00+05:30", zone)).isEqualTo(expected);
            assertThat(TolerantTimestamps.toInstant("2026-10-20T00:30:00-04:00", zone)).isEqualTo(expected);
            assertThat(TolerantTimestamps.toInstant("2026-10-20T04:30:00.123456Z", zone))
                    .isEqualTo(expected.plusNanos(123_456_000));
            assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00:00+05:30[Asia/Kolkata]", zone)).isEqualTo(expected);
        }
    }

    @Test
    void zoneLessTextIsReadInTheSourceZone() {
        assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00:00", IST)).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00:00", UTC)).isEqualTo(Instant.parse("2026-10-20T10:00:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00:00", NEW_YORK)).isEqualTo(Instant.parse("2026-10-20T14:00:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00", IST)).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00:00.5", UTC)).isEqualTo(Instant.parse("2026-10-20T10:00:00.5Z"));
    }

    @Test
    void sqlStyleSpaceSeparatorIsAccepted() {
        assertThat(TolerantTimestamps.toInstant("2026-10-20 10:00:00", IST)).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-10-20 10:00:00Z", IST)).isEqualTo(Instant.parse("2026-10-20T10:00:00Z"));
    }

    @Test
    void dateOnlyIsTheStartOfThatDayInTheSourceZone() {
        assertThat(TolerantTimestamps.toInstant("2026-10-20", IST)).isEqualTo(Instant.parse("2026-10-19T18:30:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-10-20", UTC)).isEqualTo(Instant.parse("2026-10-20T00:00:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-10-20", NEW_YORK)).isEqualTo(Instant.parse("2026-10-20T04:00:00Z"));
    }

    @Test
    void epochNumbersAreSecondsOrMilliseconds() {
        Instant expected = Instant.parse("2026-10-20T04:30:00Z");
        assertThat(TolerantTimestamps.toInstant(expected.getEpochSecond(), IST)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant(expected.toEpochMilli(), IST)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant((int) expected.getEpochSecond(), IST)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant(String.valueOf(expected.getEpochSecond()), IST)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant(String.valueOf(expected.toEpochMilli()), IST)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant(Double.NaN, IST)).isNull();
        assertThat(TolerantTimestamps.toInstant("12345", IST)).isNull();
    }

    @Test
    void javaArrayFormIsZoneLess() {
        assertThat(TolerantTimestamps.toInstant(List.of(2026, 10, 20, 10, 0, 0), IST)).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
        assertThat(TolerantTimestamps.toInstant(List.of(2026, 10, 20, 10, 0, 0), UTC)).isEqualTo(Instant.parse("2026-10-20T10:00:00Z"));
        assertThat(TolerantTimestamps.toInstant(new int[] {2026, 10, 20, 10, 0, 0, 500_000_000}, UTC))
                .isEqualTo(Instant.parse("2026-10-20T10:00:00.5Z"));
        assertThat(TolerantTimestamps.toInstant(List.of(2026, 10, 20), UTC)).isEqualTo(Instant.parse("2026-10-20T00:00:00Z"));
        assertThat(TolerantTimestamps.toInstant(List.of(2026, 10), UTC)).isNull();
        assertThat(TolerantTimestamps.toInstant(List.of(2026, 13, 40), UTC)).isNull();
        assertThat(TolerantTimestamps.toInstant(List.of("a", "b", "c"), UTC)).isNull();
    }

    @Test
    void nullBlankAndGarbageAreNullAndNeverThrow() {
        assertThat(TolerantTimestamps.toInstant(null, IST)).isNull();
        assertThat(TolerantTimestamps.toInstant("", IST)).isNull();
        assertThat(TolerantTimestamps.toInstant("   ", IST)).isNull();
        assertThat(TolerantTimestamps.toInstant("not a date", IST)).isNull();
        assertThat(TolerantTimestamps.toInstant("2026-13-45T99:00:00", IST)).isNull();
        assertThat(TolerantTimestamps.toInstant("2026-10-20T10:00:00+99:00", IST)).isNull();
        assertThat(TolerantTimestamps.toInstant(new Object(), IST)).isNull();
        assertThat(TolerantTimestamps.toInstant(true, IST)).isNull();
        assertThat(TolerantTimestamps.toInstant("2026-10-20", null)).isNull();
        assertThat(TolerantTimestamps.toLegacyLocalDateTime("garbage", IST, IST)).isNull();
        assertThat(TolerantTimestamps.toLegacyLocalDateTime(null, IST, IST)).isNull();
        Instant fallback = Instant.parse("2000-01-01T00:00:00Z");
        assertThat(TolerantTimestamps.toInstantOrElse("garbage", IST, fallback)).isEqualTo(fallback);
        assertThat(TolerantTimestamps.toInstantOrElse("2026-10-20T04:30:00Z", IST, fallback)).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
    }

    @Test
    void leapDay() {
        assertThat(TolerantTimestamps.toInstant("2024-02-29T12:00:00", UTC)).isEqualTo(Instant.parse("2024-02-29T12:00:00Z"));
        assertThat(TolerantTimestamps.toInstant("2024-02-29", UTC)).isEqualTo(Instant.parse("2024-02-29T00:00:00Z"));
        assertThat(TolerantTimestamps.toInstant("2023-02-29T12:00:00", UTC)).isNull();
        assertThat(TolerantTimestamps.toInstant("2023-02-29", UTC)).isNull();
        assertThat(TolerantTimestamps.toInstant(List.of(2023, 2, 29, 1, 0, 0), UTC)).isNull();
    }

    @Test
    void daylightSavingSourceZone() {
        // spring forward 2026-03-08 02:00 -> 03:00 in New York: 02:30 does not exist and moves forward to 03:30 EDT
        assertThat(TolerantTimestamps.toInstant("2026-03-08T02:30:00", NEW_YORK)).isEqualTo(Instant.parse("2026-03-08T07:30:00Z"));
        // fall back 2026-11-01 02:00 -> 01:00: 01:30 occurs twice, the earlier (EDT) is used
        assertThat(TolerantTimestamps.toInstant("2026-11-01T01:30:00", NEW_YORK)).isEqualTo(Instant.parse("2026-11-01T05:30:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-07-01T12:00:00", NEW_YORK)).isEqualTo(Instant.parse("2026-07-01T16:00:00Z"));
        assertThat(TolerantTimestamps.toInstant("2026-01-01T12:00:00", NEW_YORK)).isEqualTo(Instant.parse("2026-01-01T17:00:00Z"));
    }

    @Test
    void javaTimeAndDateTypes() {
        Instant expected = Instant.parse("2026-10-20T04:30:00Z");
        assertThat(TolerantTimestamps.toInstant(expected, NEW_YORK)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant(Date.from(expected), NEW_YORK)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant(LocalDateTime.of(2026, 10, 20, 10, 0), IST)).isEqualTo(expected);
        assertThat(TolerantTimestamps.toInstant(java.time.LocalDate.of(2026, 10, 20), IST)).isEqualTo(Instant.parse("2026-10-19T18:30:00Z"));
    }

    @Test
    void legacyLocalDateTimeKeepsZoneLessAsWrittenAndConvertsInstants() {
        LocalDateTime ten = LocalDateTime.of(2026, 10, 20, 10, 0);
        // zone-less read in the legacy zone is returned untouched
        assertThat(TolerantTimestamps.toLegacyLocalDateTime("2026-10-20T10:00:00", IST, IST)).isEqualTo(ten);
        assertThat(TolerantTimestamps.toLegacyLocalDateTime(List.of(2026, 10, 20, 10, 0, 0), IST, IST)).isEqualTo(ten);
        assertThat(TolerantTimestamps.toLegacyLocalDateTime(ten, IST, IST)).isEqualTo(ten);
        // an offset / Z value becomes the legacy wall-clock of the same instant
        assertThat(TolerantTimestamps.toLegacyLocalDateTime("2026-10-20T04:30:00Z", IST, IST)).isEqualTo(ten);
        assertThat(TolerantTimestamps.toLegacyLocalDateTime("2026-10-20T10:00:00+05:30", UTC, IST)).isEqualTo(ten);
        assertThat(TolerantTimestamps.toLegacyLocalDateTime(Date.from(Instant.parse("2026-10-20T04:30:00Z")), IST, IST)).isEqualTo(ten);
        // zone-less from another source zone is shifted into the legacy zone
        assertThat(TolerantTimestamps.toLegacyLocalDateTime("2026-10-20T04:30:00", UTC, IST)).isEqualTo(ten);
        // nonexistent legacy wall-clock is not normalised when read in the same zone
        LocalDateTime gap = LocalDateTime.of(2026, 3, 8, 2, 30);
        assertThat(TolerantTimestamps.toLegacyLocalDateTime("2026-03-08T02:30:00", NEW_YORK, NEW_YORK)).isEqualTo(gap);
    }

    @Test
    void jsonNodesAreAdapted() throws Exception {
        var node = new ObjectMapper().readTree(
                "{\"a\":\"2026-10-20T10:00:00\",\"b\":[2026,10,20,10,0,0,5],\"c\":1792470600,\"d\":null,\"e\":{\"x\":1},\"f\":true}");
        assertThat(TolerantTimestamps.toInstant(JsonTimestamps.raw(node, "a"), IST)).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
        assertThat(TolerantTimestamps.toInstant(JsonTimestamps.raw(node, "b"), IST)).isEqualTo(Instant.parse("2026-10-20T04:30:00.000000005Z"));
        assertThat(TolerantTimestamps.toInstant(JsonTimestamps.raw(node, "c"), IST)).isEqualTo(Instant.ofEpochSecond(1792470600L));
        assertThat(JsonTimestamps.raw(node, "d")).isNull();
        assertThat(JsonTimestamps.raw(node, "e")).isNull();
        assertThat(JsonTimestamps.raw(node, "f")).isNull();
        assertThat(JsonTimestamps.raw(node, "missing")).isNull();
        assertThat(JsonTimestamps.raw(null, "a")).isNull();
    }
}
