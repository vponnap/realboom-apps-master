package com.railcab.config.coverage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.config.coverage.application.CoveragePage;
import com.railcab.config.coverage.application.CoverageRunService;
import com.railcab.config.coverage.config.CoverageProperties;
import com.railcab.config.coverage.domain.CoverageRun;
import com.railcab.config.coverage.domain.CoverageRunNotFoundException;
import com.railcab.config.coverage.domain.CoverageRunRepository;
import com.railcab.config.coverage.domain.CoverageRunSummary;
import com.railcab.config.coverage.domain.CoverageValidationException;
import com.railcab.configtest.support.MutableClock;

/** Use-case tests with an in-memory port and a controllable clock: summary fields, retention, paging cap. */
class CoverageRunServiceTest {

    private static final Instant START = Instant.parse("2026-10-20T10:00:00Z");

    private final InMemoryRuns store = new InMemoryRuns();
    private final MutableClock clock = new MutableClock(START);

    private CoverageRunService service(int retained) {
        return new CoverageRunService(store, new CoverageProperties(retained), clock);
    }

    @Test
    void uploadStoresTheDocumentWithServerSideFields() {
        CoverageRunSummary s = service(90).upload(CoverageTestDocuments.valid(), "user-7");
        assertThat(s.uploadedBy()).isEqualTo("user-7");
        assertThat(s.createdAt()).isEqualTo(START);
        assertThat(s.gitBranch()).isEqualTo("dev");
        assertThat(s.gitCommit()).isEqualTo("abc1234");
        assertThat(s.projectCount()).isEqualTo(2);
        assertThat(s.okCount()).isEqualTo(1);
        assertThat(s.missingCount()).isEqualTo(1);
        assertThat(s.atTargetCount()).isEqualTo(1);
        assertThat(s.belowFloorCount()).isZero();
        assertThat(java.util.UUID.fromString(s.runId())).isNotNull();
        assertThat(store.runs).hasSize(1);
    }

    @Test
    void anInvalidDocumentIsNotStored() {
        var doc = CoverageTestDocuments.valid();
        doc.put("schemaVersion", 3);
        assertThatThrownBy(() -> service(90).upload(doc, "u")).isInstanceOf(CoverageValidationException.class);
        assertThat(store.runs).isEmpty();
    }

    @Test
    void theNinetyFirstRunDeletesTheOldestAndKeepsTheNewest() {
        CoverageRunService svc = service(90);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 91; i++) {
            clock.advance(Duration.ofMinutes(1));
            ids.add(svc.upload(CoverageTestDocuments.valid(), "u").runId());
        }
        assertThat(store.runs).hasSize(90);
        assertThat(store.ids()).doesNotContain(ids.get(0)).contains(ids.get(1), ids.get(90));
    }

    @Test
    void retentionNeverDeletesTheNewRunEvenWhenTimestampsTie() {
        CoverageRunService svc = service(2);
        String last = null;
        for (int i = 0; i < 6; i++) { // the clock never moves: every run has the same createdAt
            last = svc.upload(CoverageTestDocuments.valid(), "u").runId();
            assertThat(store.ids()).contains(last);
        }
        assertThat(store.runs.size()).isBetween(2, 3);
        assertThat(store.ids()).contains(last);
    }

    @Test
    void retentionIsIdempotentAndHandlesFewerRunsThanTheLimit() {
        CoverageRunService svc = service(5);
        for (int i = 0; i < 3; i++) {
            clock.advance(Duration.ofMinutes(1));
            svc.upload(CoverageTestDocuments.valid(), "u");
        }
        assertThat(store.runs).hasSize(3);
        assertThat(store.deleted).isZero();
    }

    @Test
    void listCapsTheSizeAtFiftyAndClampsLowValues() {
        CoverageRunService svc = service(90);
        CoveragePage big = svc.list(0, 5000);
        assertThat(big.size()).isEqualTo(50);
        assertThat(svc.list(-3, 0).size()).isEqualTo(1);
        assertThat(svc.list(-3, 0).page()).isZero();
    }

    @Test
    void unknownRunIsNotFound() {
        assertThatThrownBy(() -> service(90).get("nope")).isInstanceOf(CoverageRunNotFoundException.class);
    }

    @Test
    void retainedRunsSettingIsValidatedByBinding() {
        jakarta.validation.Validator v = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();
        assertThat(v.validate(new CoverageProperties(90))).isEmpty();
        assertThat(v.validate(new CoverageProperties(0))).hasSize(1);
        assertThat(v.validate(new CoverageProperties(1001))).hasSize(1);
    }

    /** Port double ordered like the real adapters: createdAt descending, then runId ascending. */
    private static final class InMemoryRuns implements CoverageRunRepository {
        final List<CoverageRun> runs = new ArrayList<>();
        int deleted;

        private List<CoverageRun> sorted() {
            return runs.stream().sorted(Comparator.comparing((CoverageRun r) -> r.summary().createdAt()).reversed()
                    .thenComparing(r -> r.summary().runId())).toList();
        }

        List<String> ids() {
            return runs.stream().map(r -> r.summary().runId()).toList();
        }

        @Override
        public void save(CoverageRun run) {
            runs.add(run);
        }

        @Override
        public List<CoverageRunSummary> findSummaries(int page, int size) {
            return sorted().stream().skip((long) page * size).limit(size).map(CoverageRun::summary).toList();
        }

        @Override
        public long count() {
            return runs.size();
        }

        @Override
        public Optional<CoverageRun> findById(String runId) {
            return runs.stream().filter(r -> r.summary().runId().equals(runId)).findFirst();
        }

        @Override
        public List<String> newestRunIds(int limit) {
            return sorted().stream().limit(limit).map(r -> r.summary().runId()).toList();
        }

        @Override
        public int deleteByIds(Collection<String> runIds) {
            int before = runs.size();
            runs.removeIf(r -> runIds.contains(r.summary().runId()));
            deleted += before - runs.size();
            return before - runs.size();
        }
    }
}
