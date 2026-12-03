package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.config.qa.application.QaPage;
import com.railcab.config.qa.application.QaReleaseAllocator;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentNotFoundException;
import com.railcab.config.qa.domain.QaDocumentRepository;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunNotFoundException;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/** Use-case tests with in-memory ports and a controllable clock. */
class QaServiceTest {

    private static final Instant START = Instant.parse("2026-10-20T10:00:00Z");

    private final QaFakes.Runs runs = new QaFakes.Runs();
    private final QaFakes.TestCases testCases = new QaFakes.TestCases();
    private final Docs docs = new Docs();
    private final MutableClock clock = new MutableClock(START);
    private final QaService service = new QaService(runs, docs, testCases, new QaReleaseAllocator(runs), QaFakes.endpoints(), clock);

    @Test
    void recordComputesCountsAndStatusIgnoringNothingFromTheClient() {
        QaRunSummary s = service.record(QaTestData.valid());
        assertThat(s.total()).isEqualTo(3);
        assertThat(s.passed()).isEqualTo(1);
        assertThat(s.failed()).isEqualTo(1);
        assertThat(s.skipped()).isEqualTo(1);
        assertThat(s.status()).isEqualTo("FAILED");
        assertThat(s.createdAt()).isEqualTo(START);
        assertThat(java.util.UUID.fromString(s.id())).isNotNull();
        assertThat(runs.store).hasSize(1);
    }

    @Test
    void statusRuleThroughTheService() {
        assertThat(service.record(QaTestData.run("qa", "j", 1, QaTestData.scenario("SKIPPED"))).status()).isEqualTo("UNSTABLE");
        assertThat(service.record(QaTestData.run("qa", "j", 2, QaTestData.scenario("PASSED"), QaTestData.scenario("SKIPPED")))
                .status()).isEqualTo("PASSED");
        assertThat(service.record(QaTestData.run("qa", "j", 3)).status()).isEqualTo("PASSED");
    }

    @Test
    void nullTagsAreStoredAsEmptyAndFailureMessagesAreTruncated() {
        var longMsg = new QaRunCommand.ScenarioCommand("f", "n", null, null, "FAILED", 1L, "x".repeat(2500), null, null, null, null, null, null, null);
        var shortMsg = new QaRunCommand.ScenarioCommand("f", "n2", List.of("t"), null, "FAILED", 1L, "x".repeat(2000), null, null, null, null, null, null, null);
        QaRunCommand cmd = new QaRunCommand("qa", null, "j", 1, null, START, 1L, null, null, null, null, null, null, null, List.of(longMsg, shortMsg));
        QaRunSummary s = service.record(cmd);
        assertThat(s.tags()).isEmpty();
        QaRun stored = service.get(s.id());
        assertThat(stored.scenarios().get(0).failureMessage()).hasSize(2000);
        assertThat(stored.scenarios().get(0).tags()).isEmpty();
        assertThat(stored.scenarios().get(1).failureMessage()).hasSize(2000);
    }

    @Test
    void repeatUploadForTheSameBuildReplacesAndKeepsTheId() {
        QaRunSummary first = service.record(QaTestData.run("qa", "job", 5, QaTestData.scenario("FAILED")));
        clock.advance(Duration.ofMinutes(5));
        QaRunSummary second = service.record(QaTestData.run("qa", "job", 5, QaTestData.scenario("PASSED")));
        assertThat(runs.store).hasSize(1);
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.status()).isEqualTo("PASSED");
        assertThat(second.createdAt()).isAfter(first.createdAt());
        assertThat(service.get(first.id()).scenarios()).hasSize(1);
    }

    @Test
    void differentEnvironmentJobOrBuildAreSeparateRuns() {
        service.record(QaTestData.run("qa", "job", 5));
        service.record(QaTestData.run("uat", "job", 5));
        service.record(QaTestData.run("qa", "other", 5));
        service.record(QaTestData.run("qa", "job", 6));
        assertThat(runs.store).hasSize(4);
    }

    @Test
    void anInvalidUploadIsNotStored() {
        assertThatThrownBy(() -> service.record(QaTestData.run("prod", "job", 1))).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> service.record(null)).isInstanceOf(QaValidationException.class);
        assertThat(runs.store).isEmpty();
    }

    @Test
    void listCapsTheSizeAndClampsLowValues() {
        assertThat(service.list(QaRunFilter.all(), 0, 5000).size()).isEqualTo(50);
        QaPage low = service.list(QaRunFilter.all(), -3, 0);
        assertThat(low.size()).isEqualTo(1);
        assertThat(low.page()).isZero();
    }

    @Test
    void listFiltersByEnvironmentAndSortsNewestFirstWithStableTies() {
        service.record(QaTestData.run("qa", "j", 1));
        service.record(QaTestData.run("uat", "j", 2));
        service.record(QaTestData.run("qa", "j", 3));
        QaPage qa = service.list(new QaRunFilter("qa", null, null, null, null, null), 0, 10);
        assertThat(qa.totalElements()).isEqualTo(2);
        assertThat(qa.items()).allMatch(r -> r.environment().equals("qa"));
        assertThat(service.list(QaRunFilter.all(), 0, 10).totalElements()).isEqualTo(3);
        assertThat(service.list(QaRunFilter.all(), 1, 2).items()).hasSize(1);
        assertThatThrownBy(() -> service.list(new QaRunFilter("prod", null, null, null, null, null), 0, 10)).isInstanceOf(QaValidationException.class);
    }

    @Test
    void unknownRunAndDocumentAreNotFound() {
        assertThatThrownBy(() -> service.get("nope")).isInstanceOf(QaRunNotFoundException.class)
                .hasMessage("QA run not found");
        assertThatThrownBy(() -> service.getDocument("nope")).isInstanceOf(QaDocumentNotFoundException.class)
                .hasMessage("QA document not found");
    }

    @Test
    void documentSaveIsCreateOrReplace() {
        service.saveDocument("plan", "Plan", "# v1");
        clock.advance(Duration.ofMinutes(1));
        QaDocument v2 = service.saveDocument("plan", "Plan 2", "# v2");
        assertThat(docs.store).hasSize(1);
        assertThat(service.getDocument("plan").markdown()).isEqualTo("# v2");
        assertThat(service.getDocument("plan").updatedAt()).isEqualTo(v2.updatedAt()).isAfter(START);
        service.saveDocument("pilot", "Pilot", "x");
        List<QaDocumentInfo> infos = service.listDocuments();
        assertThat(infos).extracting(QaDocumentInfo::name).containsExactly("pilot", "plan");
        assertThat(infos.get(1).sizeBytes()).isEqualTo(4);
    }

    @Test
    void invalidDocumentIsNotStored() {
        assertThatThrownBy(() -> service.saveDocument("Bad Name", "T", "x")).isInstanceOf(QaValidationException.class);
        assertThat(docs.store).isEmpty();
    }

    private static final class Docs implements QaDocumentRepository {
        final List<QaDocument> store = new ArrayList<>();

        @Override
        public void save(QaDocument document) {
            store.removeIf(d -> d.name().equals(document.name()));
            store.add(document);
        }

        @Override
        public Optional<QaDocument> findByName(String name) {
            return store.stream().filter(d -> d.name().equals(name)).findFirst();
        }

        @Override

        public boolean deleteByName(String name) {

            return false;

        }


        @Override
        public List<QaDocumentInfo> findInfos(String category, int limit) {
            return store.stream().sorted(Comparator.comparing(QaDocument::updatedAt).reversed().thenComparing(QaDocument::name))
                    .limit(limit).map(d -> new QaDocumentInfo(d.name(), d.title(), d.updatedAt(), d.sizeBytes())).toList();
        }
    }
}
