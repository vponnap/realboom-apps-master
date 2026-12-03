package com.railcab.searchsync.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.application.plan.JobPlanner;
import com.railcab.searchsync.application.plan.SourceRegistry;
import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.job.IndexCheck;
import com.railcab.searchsync.domain.job.IndexStrategy;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.JobTarget;
import com.railcab.searchsync.domain.job.Ownership;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.domain.job.Transform;
import com.railcab.searchsync.domain.job.Tuning;
import com.railcab.searchsync.domain.job.WriteMode;
import com.railcab.searchsync.support.InMemorySource;
import com.railcab.searchsync.support.TestJobs;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The planner rejects anything unsafe or inconsistent before a single row is read or written. */
class JobPlannerTest {

    private final JobPlanner planner = new JobPlanner(new SourceRegistry(List.of(new InMemorySource())), Set.of("mem"), Set.of("mask"),
            SyncSettings.defaults("railcab-search"));

    private static JobSpec job(String model, Ownership ownership, String tenant, List<FieldMapping> fields) {
        return new JobSpec("j", model, ownership, WriteMode.INDEX,
                new SourceSpec("memory", "mem", "t", null, List.of(), null, "id", tenant, "changed", IndexCheck.ENFORCE, null, null),
                fields, new JobTarget("railcab-search", IndexStrategy.IN_PLACE), Tuning.defaults());
    }

    private static final List<FieldMapping> ONE = List.of(FieldMapping.copy("text1", "a"));

    @Test
    void aValidJobIsPlanned() {
        assertThat(planner.plan(TestJobs.users(), TestJobs.options(SyncMode.FULL)).job().name()).isEqualTo("users");
    }

    @Test
    void anOrganizationJobWithoutATenantColumnIsRefused() {
        assertThatThrownBy(() -> planner.plan(job("USER", Ownership.TENANT, null, ONE), TestJobs.options(SyncMode.FULL)))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining("source.tenant");
    }

    @Test
    void organizationModelsCannotBeDeclaredSystem() {
        assertThatThrownBy(() -> planner.plan(job("USER", Ownership.SYSTEM, null, ONE), TestJobs.options(SyncMode.FULL)))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining("ownership");
        assertThatThrownBy(() -> planner.plan(job("ROLE", Ownership.TENANT, "tenant", ONE), TestJobs.options(SyncMode.FULL)))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining("TENANT_OR_SHARED");
        assertThat(planner.plan(job("ROLE", Ownership.TENANT_OR_SHARED, "tenant", ONE), TestJobs.options(SyncMode.FULL))).isNotNull();
        assertThat(planner.plan(job("TENANT", Ownership.SYSTEM, null, ONE), TestJobs.options(SyncMode.FULL))).isNotNull();
    }

    @Test
    void aSystemJobMustNotDeclareATenantColumn() {
        assertThatThrownBy(() -> planner.plan(job("TENANT", Ownership.SYSTEM, "tenant", ONE), TestJobs.options(SyncMode.FULL)))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining("SYSTEM");
    }

    @Test
    void unknownModelConnectionOrSourceTypeIsRefused() {
        assertThatThrownBy(() -> planner.plan(job("NOPE", Ownership.SYSTEM, null, ONE), TestJobs.options(SyncMode.FULL)))
                .hasMessageContaining("unknown model");
        JobSpec badConnection = new JobSpec("j", "TENANT", Ownership.SYSTEM, WriteMode.INDEX,
                new SourceSpec("memory", "other", "t", null, null, null, "id", null, null, null, null, null), ONE,
                new JobTarget("i", null), Tuning.defaults());
        assertThatThrownBy(() -> planner.plan(badConnection, TestJobs.options(SyncMode.FULL))).hasMessageContaining("is not defined or has no url");
        JobSpec badType = new JobSpec("j", "TENANT", Ownership.SYSTEM, WriteMode.INDEX,
                new SourceSpec("ftp", "mem", "t", null, null, null, "id", null, null, null, null, null), ONE,
                new JobTarget("i", null), Tuning.defaults());
        assertThatThrownBy(() -> planner.plan(badType, TestJobs.options(SyncMode.FULL))).hasMessageContaining("no source type");
    }

    @Test
    void fieldMappingsAreChecked() {
        assertThatThrownBy(() -> planner.plan(job("TENANT", Ownership.SYSTEM, null, List.of(FieldMapping.copy("ownerKey", "x"))),
                TestJobs.options(SyncMode.FULL))).hasMessageContaining("not a search slot");
        assertThatThrownBy(() -> planner.plan(job("TENANT", Ownership.SYSTEM, null, List.of(FieldMapping.copy("text16", "x"))),
                TestJobs.options(SyncMode.FULL))).hasMessageContaining("not a search slot");
        assertThatThrownBy(() -> planner.plan(job("TENANT", Ownership.SYSTEM, null,
                List.of(FieldMapping.copy("text1", "x"), FieldMapping.copy("text1", "y"))), TestJobs.options(SyncMode.FULL)))
                .hasMessageContaining("mapped twice");
        assertThatThrownBy(() -> planner.plan(job("TENANT", Ownership.SYSTEM, null, List.of(FieldMapping.copy("date1", "x"))),
                TestJobs.options(SyncMode.FULL))).hasMessageContaining("date slot");
        assertThatThrownBy(() -> planner.plan(job("TENANT", Ownership.SYSTEM, null,
                List.of(new FieldMapping("text1", List.of("a"), Transform.CUSTOM, null, null, 0, "unknown", null))),
                TestJobs.options(SyncMode.FULL))).hasMessageContaining("unregistered transformer");
        assertThat(planner.plan(job("TENANT", Ownership.SYSTEM, null,
                List.of(new FieldMapping("text1", List.of("a"), Transform.CUSTOM, null, null, 0, "mask", null))),
                TestJobs.options(SyncMode.FULL))).isNotNull();
    }

    @Test
    void rebuildAliasIsRejectedAsNotImplemented() {
        JobSpec job = new JobSpec("j", "TENANT", Ownership.SYSTEM, WriteMode.INDEX,
                new SourceSpec("memory", "mem", "t", null, null, null, "id", null, null, null, null, null), ONE,
                new JobTarget("i", IndexStrategy.REBUILD_ALIAS), Tuning.defaults());
        assertThatThrownBy(() -> planner.plan(job, TestJobs.options(SyncMode.FULL))).hasMessageContaining("not implemented");
    }

    @Test
    void dateRangeNeedsBoundedOrderedInstants() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        JobSpec job = TestJobs.users();
        assertThatThrownBy(() -> planner.plan(job, TestJobs.options(SyncMode.DATE_RANGE))).hasMessageContaining("both --from and --to");
        assertThatThrownBy(() -> planner.plan(job, new RunOptions(SyncMode.DATE_RANGE, false, from, from, null, false, "k")))
                .hasMessageContaining("before");
        assertThatThrownBy(() -> planner.plan(job, new RunOptions(SyncMode.DATE_RANGE, false, from, from.plus(Duration.ofDays(32)), null,
                false, "k"))).hasMessageContaining("between");
        assertThat(planner.plan(job, new RunOptions(SyncMode.DATE_RANGE, false, from, from.plus(Duration.ofDays(31)), null, false, "k")))
                .isNotNull();
        assertThatThrownBy(() -> planner.plan(job, new RunOptions(SyncMode.FULL, false, from, from.plusSeconds(60), null, false, "k")))
                .hasMessageContaining("DATE_RANGE");
    }

    @Test
    void updatedAtModesNeedAnUpdatedAtColumnAndASupportedIndexCheck() {
        JobSpec noUpdated = new JobSpec("j", "TENANT", Ownership.SYSTEM, WriteMode.INDEX,
                new SourceSpec("memory", "mem", "t", null, null, null, "id", null, null, null, null, null), ONE,
                new JobTarget("i", null), Tuning.defaults());
        assertThatThrownBy(() -> planner.plan(noUpdated, TestJobs.options(SyncMode.INCREMENTAL))).hasMessageContaining("updated-at");
    }

    @Test
    void confirmAndTenantAreOnlyAcceptedWhereTheyMakeSense() {
        assertThatThrownBy(() -> planner.plan(TestJobs.users(), TestJobs.options(SyncMode.FULL).confirmed()))
                .hasMessageContaining("--confirm");
        JobSpec system = job("TENANT", Ownership.SYSTEM, null, ONE);
        assertThatThrownBy(() -> planner.plan(system, TestJobs.options(SyncMode.FULL).forTenant("t1")))
                .hasMessageContaining("--tenant");
        assertThat(planner.plan(TestJobs.users(), TestJobs.options(SyncMode.FULL).forTenant("t1"))).isNotNull();
    }
}
