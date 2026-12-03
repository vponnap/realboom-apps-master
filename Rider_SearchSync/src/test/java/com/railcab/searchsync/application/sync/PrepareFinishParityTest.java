package com.railcab.searchsync.application.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.application.mapping.DocumentFactory;
import com.railcab.searchsync.application.mapping.FieldMapper;
import com.railcab.searchsync.application.mapping.TransformEngine;
import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.domain.error.ParityMismatchException;
import com.railcab.searchsync.domain.error.RejectedRecordsException;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.support.FakeSearchIndex;
import com.railcab.searchsync.support.InMemorySource;
import com.railcab.searchsync.support.InMemoryStores;
import com.railcab.searchsync.support.TestJobs;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Index lifecycle rules per mode, watermark advance rules, and the parity check. */
class PrepareFinishParityTest {

    private final FakeSearchIndex index = new FakeSearchIndex();
    private final InMemorySource source = new InMemorySource();
    private final InMemoryStores.Watermarks watermarks = new InMemoryStores.Watermarks();
    private final InMemoryStores.Rejected rejected = new InMemoryStores.Rejected();
    private final SyncSettings settings = SyncSettings.defaults("railcab-search");

    private Plan plan(RunOptions options) {
        return new Plan(TestJobs.users(), options, source);
    }

    private RunContext run(Plan plan) {
        return TestJobs.run(plan.job(), plan.options(), rejected);
    }

    @Test
    void fullCreatesAMissingIndexButNeverDeletesAnExistingOne() {
        Plan plan = plan(TestJobs.options(SyncMode.FULL));
        new TargetPreparer(index, watermarks, settings).prepare(plan, run(plan));
        assertThat(index.created).containsExactly("railcab-search");
        index.created.clear();
        new TargetPreparer(index, watermarks, settings).prepare(plan, run(plan));
        assertThat(index.created).isEmpty();
        assertThat(index.events).containsExactly("create:railcab-search");
    }

    @Test
    void aDryRunNeverCreatesTheIndex() {
        Plan plan = plan(TestJobs.options(SyncMode.FULL).asDryRun());
        new TargetPreparer(index, watermarks, settings).prepare(plan, run(plan));
        assertThat(index.created).isEmpty();
    }

    @Test
    void otherModesRefuseToCreateAnIndex() {
        for (SyncMode mode : List.of(SyncMode.INCREMENTAL, SyncMode.RECONCILE, SyncMode.PARITY)) {
            Plan plan = plan(TestJobs.options(mode));
            assertThatThrownBy(() -> new TargetPreparer(index, watermarks, settings).prepare(plan, run(plan)))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("never creates an index");
        }
        assertThat(index.created).isEmpty();
    }

    @Test
    void dateRangeNeedsExactlyOneConcreteTargetAndASupportingSourceIndex() {
        index.indices.add("railcab-search");
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Plan plan = plan(new RunOptions(SyncMode.DATE_RANGE, false, from, from.plusSeconds(3600), null, false, "k"));
        index.concrete = List.of("a", "b");
        assertThatThrownBy(() -> new TargetPreparer(index, watermarks, settings).prepare(plan, run(plan)))
                .hasMessageContaining("exactly one concrete");
        index.concrete = List.of("railcab-search");
        source.indexPresent = false;
        assertThatThrownBy(() -> new TargetPreparer(index, watermarks, settings).prepare(plan, run(plan)))
                .hasMessageContaining("no index on changed");
        source.indexPresent = true;
        RunContext run = run(plan);
        new TargetPreparer(index, watermarks, settings).prepare(plan, run);
        assertThat(run.readFrom()).isEqualTo(from);
    }

    @Test
    void incrementalNeedsAWatermarkAndReadsFromItMinusTheOverlap() {
        index.indices.add("railcab-search");
        Plan plan = plan(TestJobs.options(SyncMode.INCREMENTAL));
        assertThatThrownBy(() -> new TargetPreparer(index, watermarks, settings).prepare(plan, run(plan))).hasMessageContaining("run FULL first");
        watermarks.save("users", "*", Instant.parse("2026-06-30T12:00:00Z"), "r");
        RunContext run = run(plan);
        new TargetPreparer(index, watermarks, settings).prepare(plan, run);
        assertThat(run.readFrom()).isEqualTo(Instant.parse("2026-06-30T11:50:00Z"));
    }

    @Test
    void theWatermarkAdvancesOnlyOnACleanRealRun() {
        index.indices.add("railcab-search");
        Plan plan = plan(TestJobs.options(SyncMode.FULL));
        RunContext ok = run(plan);
        ok.onRead(Instant.parse("2026-06-30T08:00:00Z"));
        ok.onRead(Instant.parse("2026-06-30T09:00:00Z"));
        ok.onTransformed(true);
        ok.onTransformed(true);
        index.seed("user:a", "USER", "a", "o");
        index.seed("user:b", "USER", "b", "o");
        new FinishService(index, watermarks, rejected).finish(plan, ok);
        assertThat(watermarks.find("users", "*")).contains(Instant.parse("2026-06-30T09:00:00Z"));
        assertThat(index.refreshed).isTrue();
    }

    @Test
    void rejectedRecordsFailTheRunAndLeaveTheWatermark() {
        Plan plan = plan(TestJobs.options(SyncMode.FULL));
        RunContext run = run(plan);
        run.onRead(Instant.parse("2026-06-30T09:00:00Z"));
        run.reject("k", "PROCESS", "bad");
        assertThatThrownBy(() -> new FinishService(index, watermarks, rejected).finish(plan, run)).isInstanceOf(RejectedRecordsException.class);
        assertThat(watermarks.values).isEmpty();
    }

    @Test
    void aDryRunWritesNoWatermarkAndDoesNotRefresh() {
        Plan plan = plan(TestJobs.options(SyncMode.FULL).asDryRun());
        RunContext run = run(plan);
        run.onRead(Instant.parse("2026-06-30T09:00:00Z"));
        new FinishService(index, watermarks, rejected).finish(plan, run);
        assertThat(watermarks.values).isEmpty();
        assertThat(index.refreshed).isFalse();
    }

    @Test
    void aTargetMissingDocumentsFailsTheValidation() {
        Plan plan = plan(TestJobs.options(SyncMode.FULL));
        RunContext run = run(plan);
        run.onTransformed(true);
        run.onTransformed(true);
        index.seed("user:a", "USER", "a", "o");
        assertThatThrownBy(() -> new FinishService(index, watermarks, rejected).finish(plan, run)).isInstanceOf(RejectedRecordsException.class)
                .hasMessageContaining("holds 1 documents");
        assertThat(watermarks.values).isEmpty();
    }

    @Test
    void incrementalNeverMovesTheWatermarkBackwards() {
        Plan plan = plan(TestJobs.options(SyncMode.INCREMENTAL));
        watermarks.save("users", "*", Instant.parse("2026-06-30T12:00:00Z"), "r");
        RunContext run = run(plan);
        run.onRead(Instant.parse("2026-06-30T11:55:00Z"));
        new FinishService(index, watermarks, rejected).finish(plan, run);
        assertThat(watermarks.find("users", "*")).contains(Instant.parse("2026-06-30T12:00:00Z"));
    }

    private DocumentFactory documents() {
        return new DocumentFactory(new FieldMapper(new TransformEngine(Map.of())), TestJobs.CLOCK);
    }

    private static Map<String, Object> user(String id, String name) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", id);
        row.put("name", name);
        row.put("email", "E@X.COM");
        row.put("tenant", "o1");
        return row;
    }

    @Test
    void parityReportsMatchingMissingAndDifferingDocuments() {
        source.table("users", List.of(user("u1", "Asha"), user("u2", "Bala"), user("u3", "Chitra")));
        Plan plan = plan(TestJobs.options(SyncMode.PARITY));
        // the index holds u1 correctly, u2 with another name, and no u3
        index.documents.put("user:u1", Map.of("model", "USER", "modelKey", "u1", "ownerKey", "o1", "text1", "Asha", "text2", "e@x.com"));
        index.documents.put("user:u2", Map.of("model", "USER", "modelKey", "u2", "ownerKey", "o1", "text1", "Other", "text2", "e@x.com"));
        SyncSettings tolerant = new SyncSettings("i", Duration.ofMinutes(10), Duration.ofDays(31), 10, 0.1, 200, 1.0, 30, -1, -1);
        ParityService.Report report = new ParityService(index, tolerant, documents()).run(plan, run(plan));
        assertThat(report.compared()).isEqualTo(3);
        assertThat(report.matching()).isEqualTo(1);
        assertThat(report.missing()).isEqualTo(1);
        assertThat(report.different()).isEqualTo(1);
        assertThat(report.examples()).anyMatch(e -> e.contains("user:u2") && e.contains("text1"));
    }

    @Test
    void parityFailsAboveTheToleranceAndSamplesOnlyTheConfiguredCount() {
        source.table("users", List.of(user("u1", "Asha"), user("u2", "Bala"), user("u3", "Chitra")));
        Plan plan = plan(TestJobs.options(SyncMode.PARITY));
        SyncSettings strict = new SyncSettings("i", Duration.ofMinutes(10), Duration.ofDays(31), 10, 0.1, 2, 0.0, 30, -1, -1);
        assertThatThrownBy(() -> new ParityService(index, strict, documents()).run(plan, run(plan))).isInstanceOf(ParityMismatchException.class)
                .hasMessageContaining("2 of 2");
    }

    @Test
    void parityPassesWhenEverythingMatches() {
        source.table("users", List.of(user("u1", "Asha")));
        Plan plan = plan(TestJobs.options(SyncMode.PARITY));
        index.documents.put("user:u1", Map.of("model", "USER", "modelKey", "u1", "ownerKey", "o1", "text1", "Asha", "text2", "e@x.com"));
        ParityService.Report report = new ParityService(index, settings, documents()).run(plan, run(plan));
        assertThat(report.matching()).isEqualTo(1);
    }
}
