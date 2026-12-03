package com.matrimonial.api.service.ops.rollup;

import com.matrimonial.api.config.AnalyticsRollupProperties;
import com.matrimonial.api.service.ops.FakeAnalyticsDailyStatsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyticsRollupJobTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-11-05");

    private final FakeAnalyticsDailyStatsRepository store = new FakeAnalyticsDailyStatsRepository();
    private final AnalyticsRollupProperties properties = new AnalyticsRollupProperties();
    private AnalyticsRollupJob job;

    @BeforeEach
    void setUp() {
        job = new AnalyticsRollupJob(store, properties, Clock.fixed(Instant.parse("2026-11-05T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void firstRunBackfillsTheWholeWindowInChunksAndNeverTouchesToday() {
        int rebuilt = job.run();

        assertThat(rebuilt).isEqualTo(366);
        assertThat(store.rebuilds).hasSize(12); // 366 days in chunks of 31
        assertThat(store.rebuilds.get(0)[0]).isEqualTo(TODAY.minusDays(366));
        assertThat(store.rebuilds.get(11)[1]).isEqualTo(TODAY);
        assertThat(store.markers).doesNotContain(TODAY);
        assertThat(store.markers).hasSize(366);
    }

    @Test
    void laterRunsOnlyRecomputeTheLastDaysAndAreIdempotent() {
        job.run();
        store.rebuilds.clear();

        assertThat(job.run()).isEqualTo(2);
        assertThat(job.run()).isEqualTo(2);

        assertThat(store.rebuilds).hasSize(2);
        assertThat(store.rebuilds.get(0)[0]).isEqualTo(TODAY.minusDays(2));
        assertThat(store.rebuilds.get(0)[1]).isEqualTo(TODAY);
        assertThat(store.markers).hasSize(366);
    }

    @Test
    void aGapInTheMiddleIsBackfilledOnItsOwn() {
        job.run();
        store.rebuilds.clear();
        store.markers.remove(TODAY.minusDays(100));
        store.markers.remove(TODAY.minusDays(99));

        assertThat(job.run()).isEqualTo(4);

        assertThat(store.rebuilds).extracting(r -> r[0]).containsExactly(TODAY.minusDays(100), TODAY.minusDays(2));
        assertThat(store.rebuilds.get(0)[1]).isEqualTo(TODAY.minusDays(98));
    }

    @Test
    void anotherInstanceHoldingTheLockMeansNothingIsDone() {
        store.lockedByOther = true;

        assertThat(job.run()).isZero();
        assertThat(store.markers).isEmpty();
    }

    @Test
    void unsupportedStoreDoesNothing() {
        store.supported = false;

        assertThat(job.run()).isZero();
        assertThat(store.rebuilds).isEmpty();
    }

    @Test
    void scheduledRunSwallowsFailures() {
        store.failReads = true;

        job.scheduledRun();

        assertThat(store.rebuilds).isEmpty();
    }

    @Test
    void contiguousRunsSplitOnGapsAndOnMaxLength() {
        TreeSet<LocalDate> days = new TreeSet<>(List.of(TODAY.minusDays(9), TODAY.minusDays(8), TODAY.minusDays(7),
                TODAY.minusDays(5), TODAY.minusDays(4)));

        List<List<LocalDate>> runs = AnalyticsRollupJob.contiguousRuns(days, 2);

        assertThat(runs).hasSize(3);
        assertThat(runs.get(0)).containsExactly(TODAY.minusDays(9), TODAY.minusDays(8));
        assertThat(runs.get(1)).containsExactly(TODAY.minusDays(7));
        assertThat(runs.get(2)).containsExactly(TODAY.minusDays(5), TODAY.minusDays(4));
    }
}
