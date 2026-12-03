package com.railcab.searchsync.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.searchsync.adapter.out.elasticsearch.SpringDataDocumentSerializer;
import com.railcab.searchsync.application.mapping.DocumentFactory;
import com.railcab.searchsync.application.mapping.FieldMapper;
import com.railcab.searchsync.application.mapping.SlotDocumentAssembler;
import com.railcab.searchsync.application.mapping.TransformEngine;
import com.railcab.searchsync.application.plan.JobPlanner;
import com.railcab.searchsync.application.plan.SourceRegistry;
import com.railcab.searchsync.config.JobSpecMapper;
import com.railcab.searchsync.config.SearchSyncProperties;
import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.Ownership;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.domain.job.WriteMode;
import com.railcab.searchsync.domain.source.SourceReaderFactory;
import com.railcab.searchsync.domain.source.SourceRecord;
import com.railcab.searchsync.support.EsTestSupport;
import com.railcab.searchsync.support.InMemorySource;
import com.railcab.searchsync.support.TestJobs;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/**
 * Golden fixtures for every shipped job: the document a job builds from a source row equals the document built from the
 * owning service's own {@code getSearchIndexFields()} logic (ported in {@link ReferenceLogic}) for the same entity, in
 * both storage shapes. Also proves the tenant value is carried into {@code ownerKey} exactly as the service does.
 */
class JobParityGoldenTest {

    private static final Instant NOW = TestJobs.NOW;
    private static final Map<String, JobSpec> JOBS = loadShippedJobs();

    private static Map<String, JobSpec> loadShippedJobs() {
        try {
            List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("jobs", new ClassPathResource("searchsync-jobs.yml"));
            StandardEnvironment env = new StandardEnvironment();
            sources.forEach(env.getPropertySources()::addLast);
            Binder binder = new Binder(ConfigurationPropertySources.get(env), new PropertySourcesPlaceholdersResolver(env));
            SearchSyncProperties props = binder.bind("searchsync", SearchSyncProperties.class).get();
            JobSpecMapper catalog = new JobSpecMapper(props.jobs(), props.index().name());
            Map<String, JobSpec> jobs = new HashMap<>();
            catalog.names().forEach(name -> jobs.put(name, catalog.require(name)));
            return jobs;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> cases() {
        return GoldenCases.all().stream().flatMap(c -> c.samples().stream().flatMap(s -> Stream.of(
                org.junit.jupiter.params.provider.Arguments.of(c.name() + " / " + s.label() + " / mongo", c.mongoJob(), s, true),
                org.junit.jupiter.params.provider.Arguments.of(c.name() + " / " + s.label() + " / sql", c.sqlJob(), s, false))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void aJobBuildsTheSameDocumentAsTheOwningService(String name, String jobName, GoldenCases.Sample sample, boolean mongo) {
        JobSpec job = JOBS.get(jobName);
        assertThat(job).as("shipped job %s", jobName).isNotNull();
        Map<String, Object> row = mongo ? sample.mongoRow() : sample.sqlRow();
        Object key = mongo ? row.get("_id") : row.get(job.source().key());
        SourceRecord record = new SourceRecord(key, null, row);

        SearchDocument actual = new DocumentFactory(new FieldMapper(new TransformEngine(Map.of())), TestJobs.CLOCK).build(job, record);

        Map<String, Object> payload = new HashMap<>(sample.serviceSlots());
        payload.put("createdAt", sample.createdAt().toString());
        SearchDocument expected = SlotDocumentAssembler.assemble(job.model(), sample.key(), payload, NOW);

        assertThat(actual.id()).isEqualTo(expected.id());
        assertThat(actual.model()).isEqualTo(expected.model());
        assertThat(actual.modelKey()).isEqualTo(expected.modelKey());
        assertThat(actual.ownerKey()).as("ownerKey carries the tenant exactly as the service does").isEqualTo(expected.ownerKey());
        assertThat(actual.slots()).isEqualTo(expected.slots());
        assertThat(actual.createdAt()).isEqualTo(expected.createdAt());
        assertThat(actual.updatedAt()).isEqualTo(expected.updatedAt());

        SpringDataDocumentSerializer serializer = EsTestSupport.serializer();
        assertThat(serializer.toIndexJson(actual)).isEqualTo(serializer.toIndexJson(expected));
    }

    @Test
    void everyOwningEntityHasAMongoAndASqlJobAndEveryShippedJobIsCovered() {
        Set<String> covered = new java.util.TreeSet<>();
        GoldenCases.all().forEach(c -> {
            covered.add(c.mongoJob());
            covered.add(c.sqlJob());
        });
        assertThat(JOBS.keySet()).isEqualTo(covered);
        assertThat(JOBS).hasSize(18);
    }

    @Test
    void everyShippedJobPassesThePlannerForItsSupportedModes() {
        SourceRegistry registry = new SourceRegistry(List.of(passThrough("mongodb"), passThrough("jdbc")));
        Set<String> connections = Set.of("uam-mongo", "uam-postgres", "dms-mongo", "dms-postgres", "nms-mongo", "nms-sql",
                "matrimony-mongo", "matrimony-sql");
        JobPlanner planner = new JobPlanner(registry, connections, Set.of(), SyncSettings.defaults("railcab-search"));
        JOBS.forEach((name, job) -> {
            assertThat(planner.plan(job, RunOptions.of(SyncMode.FULL, "k")).job().name()).isEqualTo(name);
            assertThat(planner.plan(job, RunOptions.of(SyncMode.RECONCILE, "k")).job().name()).isEqualTo(name);
            assertThat(planner.plan(job, RunOptions.of(SyncMode.PARITY, "k")).job().name()).isEqualTo(name);
            if (job.source().updatedAt() != null) {
                assertThat(planner.plan(job, RunOptions.of(SyncMode.INCREMENTAL, "k")).job().name()).isEqualTo(name);
            }
        });
    }

    @Test
    void organizationOwnedJobsDeclareATenantColumnAndSystemJobsDoNot() {
        JOBS.forEach((name, job) -> {
            if (job.ownership() == Ownership.SYSTEM) {
                assertThat(job.source().tenant()).as(name).isNull();
            } else {
                assertThat(job.source().tenant()).as(name).isNotBlank();
            }
        });
        assertThat(JOBS.get("uam-role-mongo").ownership()).isEqualTo(Ownership.TENANT_OR_SHARED);
        assertThat(JOBS.get("nms-template-sql").ownership()).isEqualTo(Ownership.TENANT_OR_SHARED);
        assertThat(JOBS.get("matrimony-profile-mongo").ownership()).isEqualTo(Ownership.OWNER);
        assertThat(JOBS.get("uam-tenant-mongo").ownership()).isEqualTo(Ownership.SYSTEM);
    }

    @Test
    void userJobsMergeSoTheUamEnricherSlotsSurvive() {
        assertThat(JOBS.get("uam-user-mongo").writeMode()).isEqualTo(WriteMode.MERGE);
        assertThat(JOBS.get("uam-user-postgres").writeMode()).isEqualTo(WriteMode.MERGE);
        List<String> mapped = JOBS.get("uam-user-mongo").fields().stream().map(f -> f.to()).toList();
        assertThat(mapped).doesNotContain("text9", "text10");
        assertThat(JOBS.entrySet().stream().filter(e -> !e.getKey().startsWith("uam-user")).map(e -> e.getValue().writeMode()))
                .containsOnly(WriteMode.INDEX);
    }

    private static SourceReaderFactory passThrough(String type) {
        return new InMemorySource() {
            @Override
            public String type() {
                return type;
            }

            @Override
            public void validate(com.railcab.searchsync.domain.job.SourceSpec spec) {
                // the real factories validate identifiers; JobSqlValidationTest covers the shipped queries with them
            }
        };
    }
}
