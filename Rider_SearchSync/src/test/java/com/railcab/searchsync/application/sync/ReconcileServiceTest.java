package com.railcab.searchsync.application.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.domain.error.SafetyAbortException;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.support.FakeSearchIndex;
import com.railcab.searchsync.support.InMemorySource;
import com.railcab.searchsync.support.InMemoryStores;
import com.railcab.searchsync.support.TestJobs;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Reconcile deletes only stale documents of its own model (and tenant), is a dry run by default, and aborts over limits. */
class ReconcileServiceTest {

    private final FakeSearchIndex index = new FakeSearchIndex();
    private final InMemorySource source = new InMemorySource();
    private final InMemoryStores.Rejected rejected = new InMemoryStores.Rejected();

    @BeforeEach
    void data() {
        source.table("users", List.of(Map.of("id", "u1", "tenant", "o1"), Map.of("id", "u2", "tenant", "o1"), Map.of("id", "u3", "tenant", "o2")));
        index.seed("user:u1", "USER", "u1", "o1");
        index.seed("user:u2", "USER", "u2", "o1");
        index.seed("user:gone1", "USER", "gone1", "o1");
        index.seed("user:gone2", "USER", "gone2", "o2");
        index.seed("user:u3", "USER", "u3", "o2");
        // another model's documents, which share keys with deleted users: they must never be touched
        index.seed("role:gone1", "ROLE", "gone1", "o1");
        index.seed("tenant:gone1", "TENANT", "gone1", null);
    }

    private ReconcileService service(int maxDeletions, double ratio) {
        SyncSettings settings = new SyncSettings("railcab-search", Duration.ofMinutes(10), Duration.ofDays(31), maxDeletions, ratio, 200, 0, 30, -1, -1);
        return new ReconcileService(index, settings, d -> {
        });
    }

    private Plan plan(RunOptions options) {
        return new Plan(TestJobs.users(), options, source);
    }

    private RunContext run(Plan plan) {
        return TestJobs.run(plan.job(), plan.options(), rejected);
    }

    @Test
    void theDefaultIsADryRunThatDeletesNothing() {
        Plan plan = plan(TestJobs.options(SyncMode.RECONCILE));
        ReconcileService.Report report = service(100, 1.0).run(plan, run(plan));
        assertThat(report.stale()).isEqualTo(2);
        assertThat(report.deleted()).isZero();
        assertThat(index.documents).containsKeys("user:gone1", "user:gone2");
        assertThat(index.requests).isEmpty();
    }

    @Test
    void explicitDryRunNeverDeletesEvenWithConfirm() {
        Plan plan = plan(TestJobs.options(SyncMode.RECONCILE).confirmed().asDryRun());
        service(100, 1.0).run(plan, run(plan));
        assertThat(index.documents).containsKeys("user:gone1", "user:gone2");
    }

    @Test
    void confirmedRunDeletesOnlyStaleDocumentsOfItsOwnModel() {
        Plan plan = plan(TestJobs.options(SyncMode.RECONCILE).confirmed());
        ReconcileService.Report report = service(100, 1.0).run(plan, run(plan));
        assertThat(report.deleted()).isEqualTo(2);
        assertThat(index.documents.keySet()).containsExactlyInAnyOrder("user:u1", "user:u2", "user:u3", "role:gone1", "tenant:gone1");
    }

    @Test
    void whenScopedToATenantOnlyThatTenantsDocumentsAreTouched() {
        Plan plan = plan(TestJobs.options(SyncMode.RECONCILE).forTenant("o1").confirmed());
        ReconcileService.Report report = service(100, 1.0).run(plan, run(plan));
        assertThat(report.deleted()).isEqualTo(1);
        assertThat(index.documents).doesNotContainKey("user:gone1").containsKey("user:gone2");
        assertThat(index.documents).containsKeys("role:gone1", "tenant:gone1", "user:u1", "user:u2", "user:u3");
    }

    @Test
    void overTheAbsoluteLimitItAbortsAndDeletesNothing() {
        Plan plan = plan(TestJobs.options(SyncMode.RECONCILE).confirmed());
        assertThatThrownBy(() -> service(1, 1.0).run(plan, run(plan))).isInstanceOf(SafetyAbortException.class)
                .hasMessageContaining("above the limit");
        assertThat(index.documents).containsKeys("user:gone1", "user:gone2");
        assertThat(index.requests).isEmpty();
    }

    @Test
    void overTheDeletionRatioItAbortsOnceThereAreEnoughStaleDocuments() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            index.seed("user:k" + String.format("%02d", i), "USER", "k" + String.format("%02d", i), "o1");
            if (i >= 15) {
                rows.add(Map.of("id", "k" + String.format("%02d", i), "tenant", "o1"));
            }
        }
        source.table("users", rows);
        Plan plan = plan(TestJobs.options(SyncMode.RECONCILE).confirmed());
        assertThatThrownBy(() -> service(1000, 0.10).run(plan, run(plan))).isInstanceOf(SafetyAbortException.class)
                .hasMessageContaining("allowed share");
    }

    @Test
    void anEmptySourceMeansEverythingIsStaleAndTripsTheGuard() {
        source.table("users", List.of());
        for (int i = 0; i < 12; i++) {
            index.seed("user:z" + i, "USER", "z" + i, "o1");
        }
        Plan plan = plan(TestJobs.options(SyncMode.RECONCILE).confirmed());
        assertThatThrownBy(() -> service(1000, 0.5).run(plan, run(plan))).isInstanceOf(SafetyAbortException.class);
        assertThat(index.documents).containsKey("user:z0");
    }

    @Test
    void aRowThatAppearedAgainBeforeTheDeletionIsKept() {
        int[] calls = {0};
        InMemorySource racing = new InMemorySource() {
            @Override
            public java.util.Set<String> existingKeys(com.railcab.searchsync.domain.job.SourceSpec spec, java.util.Collection<String> keys) {
                java.util.Set<String> found = new java.util.HashSet<>(super.existingKeys(spec, keys));
                if (++calls[0] > 1) {
                    found.add("gone1"); // the row is back by the time the deletion is about to happen
                }
                return found;
            }
        };
        racing.table("users", List.of(Map.of("id", "u1", "tenant", "o1"), Map.of("id", "u2", "tenant", "o1"), Map.of("id", "u3", "tenant", "o2")));
        Plan plan = new Plan(TestJobs.users(), TestJobs.options(SyncMode.RECONCILE).confirmed(), racing);
        ReconcileService.Report report = service(100, 1.0).run(plan, run(plan));
        assertThat(index.documents).containsKey("user:gone1").doesNotContainKey("user:gone2");
        assertThat(report.deleted()).isEqualTo(1);
    }
}
