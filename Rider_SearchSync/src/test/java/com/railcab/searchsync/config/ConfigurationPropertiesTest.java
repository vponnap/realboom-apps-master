package com.railcab.searchsync.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.Ownership;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** The bound, validated configuration: defaults, bad values failing at startup, and per-job problems failing only that job. */
class ConfigurationPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(SearchSyncProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void defaultsMatchTheDocumentedOnes() {
        runner.run(context -> {
            SearchSyncProperties props = context.getBean(SearchSyncProperties.class);
            assertThat(props.index().name()).isEqualTo("railcab-search");
            assertThat(props.index().shards()).isEqualTo(-1);
            assertThat(props.reconcile().maxDeletions()).isEqualTo(1000);
            assertThat(props.reconcile().maxDeletionRatio()).isEqualTo(0.10);
            assertThat(props.incremental().overlap()).isEqualTo(Duration.ofMinutes(10));
            assertThat(props.dateRange().maxSpan()).isEqualTo(Duration.ofDays(31));
            assertThat(props.retention().rejectedDays()).isEqualTo(30);
            assertThat(props.parity().sampleSize()).isEqualTo(200);
            assertThat(props.jobs()).isEmpty();
        });
    }

    @Test
    void outOfRangeProcessLimitsFailTheStartup() {
        runner.withPropertyValues("searchsync.reconcile.max-deletions=0").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("searchsync.reconcile.max-deletion-ratio=1.5").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("searchsync.parity.sample-size=5001").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("searchsync.retention.rejected-days=0").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void aJobMissingARequiredPartFailsTheStartup() {
        runner.withPropertyValues("searchsync.jobs.j.model=USER", "searchsync.jobs.j.ownership=TENANT").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("searchsync.jobs.j.model=USER", "searchsync.jobs.j.source.type=jdbc", "searchsync.jobs.j.source.connection=c",
                "searchsync.jobs.j.source.key=id").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void aJobIsBoundAndMappedToTheDomainWithDefaultsAndBoundedTuning() {
        runner.withPropertyValues("searchsync.jobs.j.model=user", "searchsync.jobs.j.ownership=TENANT",
                "searchsync.jobs.j.source.type=jdbc", "searchsync.jobs.j.source.connection=c", "searchsync.jobs.j.source.entity=users",
                "searchsync.jobs.j.source.key=id", "searchsync.jobs.j.source.tenant=tenant_id",
                "searchsync.jobs.j.fields[0].to=text1", "searchsync.jobs.j.fields[0].from=name",
                "searchsync.jobs.j.tuning.chunk-size=250").run(context -> {
                    SearchSyncProperties props = context.getBean(SearchSyncProperties.class);
                    var spec = new JobSpecMapper(props.jobs(), props.index().name()).require("j");
                    assertThat(spec.model()).isEqualTo("USER");
                    assertThat(spec.ownership()).isEqualTo(Ownership.TENANT);
                    assertThat(spec.tuning().chunkSize()).isEqualTo(250);
                    assertThat(spec.tuning().fetchSize()).isEqualTo(1000);
                    assertThat(spec.target().index()).isEqualTo("railcab-search");
                    assertThat(spec.fields()).singleElement().satisfies(f -> assertThat(f.from()).containsExactly("name"));
                });
    }

    @Test
    void anOutOfRangeTuningValueFailsOnlyThatJobAndOnlyWhenItIsRequested() {
        runner.withPropertyValues("searchsync.jobs.bad.model=USER", "searchsync.jobs.bad.ownership=TENANT",
                "searchsync.jobs.bad.source.type=jdbc", "searchsync.jobs.bad.source.connection=c", "searchsync.jobs.bad.source.entity=users",
                "searchsync.jobs.bad.source.key=id", "searchsync.jobs.bad.tuning.chunk-size=999999",
                "searchsync.jobs.good.model=USER", "searchsync.jobs.good.ownership=TENANT", "searchsync.jobs.good.source.type=jdbc",
                "searchsync.jobs.good.source.connection=c", "searchsync.jobs.good.source.entity=users", "searchsync.jobs.good.source.key=id")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    SearchSyncProperties props = context.getBean(SearchSyncProperties.class);
                    JobSpecMapper catalog = new JobSpecMapper(props.jobs(), props.index().name());
                    assertThat(catalog.require("good").name()).isEqualTo("good");
                    org.assertj.core.api.Assertions.assertThatThrownBy(() -> catalog.require("bad")).isInstanceOf(InvalidJobException.class)
                            .hasMessageContaining("chunk-size");
                });
    }
}
