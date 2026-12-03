package com.railcab.config.qa.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentNotFoundException;
import com.railcab.config.qa.domain.QaDocumentRepository;
import com.railcab.config.qa.domain.QaEndpointAggregator.ScenarioHits;
import com.railcab.config.qa.domain.QaEndpointHit;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunCalculator;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunNotFoundException;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaRunValidator;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaScenarioKeys;
import com.railcab.config.qa.domain.QaSuites;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseAggregator;
import com.railcab.config.qa.domain.QaTestCaseRepository;
import com.railcab.config.qa.domain.QaValidationException;

/**
 * Use cases of the QA automation screens: record a Jenkins run (idempotent per build and workspace), list and read
 * runs, and keep QA documents. Recording a run also folds its scenarios into the test case aggregates. Platform-wide
 * data: nothing here is tenant scoped.
 */
@Service
public class QaService {

    private final QaRunRepository runs;
    private final QaDocumentRepository documents;
    private final QaTestCaseRepository testCases;
    private final QaReleaseAllocator releases;
    private final QaEndpointService endpointInventory;
    private final Clock clock;

    public QaService(QaRunRepository runs, QaDocumentRepository documents, QaTestCaseRepository testCases,
                     QaReleaseAllocator releases, QaEndpointService endpointInventory, Clock clock) {
        this.runs = runs;
        this.documents = documents;
        this.testCases = testCases;
        this.releases = releases;
        this.endpointInventory = endpointInventory;
        this.clock = clock;
    }

    /**
     * Validates and stores a run, then updates the test case aggregates. Counts and status are recomputed from the
     * scenarios and failure messages are cut to 2000 characters. A repeat upload for the same environment, job, build
     * and workspace replaces the stored run (same id) and does not count its scenarios twice. A missing release is
     * derived: the release of the same build's other workspace if there is one, else the next round of the day.
     *
     * <p>The run is saved before the aggregates; the two stores are not one transaction (the Mongo adapter has none),
     * so a failure between them is repaired by uploading the run again.
     *
     * @param cmd the upload
     * @return the stored run's summary
     * @throws QaValidationException when the upload is invalid
     */
    public QaRunSummary record(QaRunCommand cmd) {
        QaRunValidator.validate(cmd);
        List<QaScenario> scenarios = cmd.scenarios().stream().map(QaService::toScenario).toList();
        QaRunCalculator.Result r = QaRunCalculator.compute(scenarios);
        String workspace = blank(cmd.workspace()) ? QaConstants.DEFAULT_WORKSPACE : cmd.workspace();
        String suite = blank(cmd.suite()) ? QaSuites.ofRun(cmd.tags()) : cmd.suite();
        Optional<QaRunSummary> existing = runs.findByBuild(cmd.environment(), cmd.jenkinsJob(), cmd.jenkinsBuildNumber(),
                workspace);
        String id = existing.map(QaRunSummary::id).orElseGet(() -> UUID.randomUUID().toString());
        String release = releaseOf(cmd, existing, suite);
        QaRunSummary summary = new QaRunSummary(id, cmd.environment(), cmd.tags() == null ? "" : cmd.tags(),
                r.status(), r.total(), r.passed(), r.failed(), r.skipped(), cmd.durationMs(), cmd.startedAt(),
                cmd.jenkinsJob(), cmd.jenkinsBuildNumber(), cmd.jenkinsUrl(), cmd.documentId(), clock.instant(),
                release, suite, workspace, blankToNull(cmd.testSetId()), blankToNull(cmd.triggeredBy()),
                reportUrlOf(cmd, existing));
        runs.save(new QaRun(summary, scenarios));
        updateTestCases(summary, scenarios, existing.isPresent());
        if (existing.isEmpty()) {
            recordEndpointHits(summary, cmd, scenarios);
        }
        return summary;
    }

    /**
     * Newest-first summaries; the size is clamped to 1..{@link QaConstants#MAX_PAGE_SIZE}.
     *
     * @param filter the optional environment, workspace, suite and release restrictions
     * @param page   zero-based page
     * @param size   requested size
     * @return the page
     * @throws QaValidationException when the environment, workspace or suite is not a known one
     */
    public QaPage list(QaRunFilter filter, int page, int size) {
        List<String> problems = new java.util.ArrayList<>();
        if (filter.environment() != null && !QaConstants.ENVIRONMENTS.contains(filter.environment())) {
            problems.add("environment: must be one of " + QaConstants.ENVIRONMENT_LIST);
        }
        if (filter.workspace() != null && !QaConstants.WORKSPACES.contains(filter.workspace())) {
            problems.add("workspace: must be UI or API");
        }
        if (filter.suite() != null && !QaConstants.SUITES.contains(filter.suite())) {
            problems.add("suite: must be REGRESSION, SMOKE or OTHER");
        }
        if (!problems.isEmpty()) {
            throw new QaValidationException(problems);
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), QaConstants.MAX_PAGE_SIZE);
        return new QaPage(runs.findSummaries(filter, safePage, safeSize), runs.count(filter), safePage, safeSize);
    }

    /**
     * One run; scenarios stored before the dashboard existed get their keys derived.
     *
     * @throws QaRunNotFoundException when no run has this id
     */
    public QaRun get(String runId) {
        QaRun run = runs.findById(runId).orElseThrow(QaRunNotFoundException::new);
        return new QaRun(run.summary(), run.scenarios().stream().map(QaScenarioKeys::complete).toList());
    }

    /**
     * Creates or replaces a document.
     *
     * @throws QaValidationException when the name, title or markdown is invalid
     */
    public QaDocument saveDocument(String name, String title, String markdown) {
        return saveDocument(name, title, markdown, null, null);
    }

    /**
     * Creates or replaces a document of a category. A missing category means QA; an API document needs a module and is named
     * {@code api-<module>}.
     *
     * @throws QaValidationException when the name, title, markdown, category or module is invalid
     */
    public QaDocument saveDocument(String name, String title, String markdown, String category, String module) {
        String cat = category == null || category.isBlank() ? QaConstants.CATEGORY_QA : category.strip();
        String mod = module == null || module.isBlank() ? null : module.strip();
        QaRunValidator.validateDocument(name, title, markdown, cat, mod);
        QaDocument doc = new QaDocument(name, title, markdown, clock.instant(), cat, mod);
        documents.save(doc);
        return doc;
    }

    /**
     * Deletes a document.
     *
     * @throws QaDocumentNotFoundException when no document has this name
     */
    public void deleteDocument(String name) {
        if (!documents.deleteByName(name)) {
            throw new QaDocumentNotFoundException();
        }
    }

    /** Documents without content, capped at {@link QaConstants#MAX_DOCUMENTS}. */
    public List<QaDocumentInfo> listDocuments() {
        return listDocuments(null);
    }

    /**
     * Documents without content, capped at {@link QaConstants#MAX_DOCUMENTS}.
     *
     * @param category QA or API; blank for both
     * @throws QaValidationException when the category is not QA or API
     */
    public List<QaDocumentInfo> listDocuments(String category) {
        String cat = category == null || category.isBlank() ? null : category.strip();
        if (cat != null && !QaConstants.DOCUMENT_CATEGORIES.contains(cat)) {
            throw new QaValidationException(List.of("category: must be QA or API"));
        }
        return documents.findInfos(cat, QaConstants.MAX_DOCUMENTS);
    }

    /** @throws QaDocumentNotFoundException when no document has this name */
    public QaDocument getDocument(String name) {
        return documents.findByName(name).orElseThrow(QaDocumentNotFoundException::new);
    }

    private String releaseOf(QaRunCommand cmd, Optional<QaRunSummary> sameWorkspace, String suite) {
        if (!blank(cmd.release())) {
            return cmd.release();
        }
        return sameWorkspace.map(QaRunSummary::release)
                .or(() -> runs.findAnyByBuild(cmd.environment(), cmd.jenkinsJob(), cmd.jenkinsBuildNumber())
                        .map(QaRunSummary::release))
                .orElseGet(() -> releases.next(cmd.environment(), suite, cmd.startedAt()));
    }

    /** The report address of the upload; a repeat upload that leaves it out keeps the one already stored. */
    private static String reportUrlOf(QaRunCommand cmd, Optional<QaRunSummary> existing) {
        return blank(cmd.reportUrl()) ? existing.map(QaRunSummary::reportUrl).orElse(null) : cmd.reportUrl().strip();
    }

    /** Feeds the endpoint inventory with the calls of a newly recorded run (a replaced upload is not counted again). */
    private void recordEndpointHits(QaRunSummary summary, QaRunCommand cmd, List<QaScenario> scenarios) {
        List<ScenarioHits> withCalls = new java.util.ArrayList<>();
        for (int i = 0; i < scenarios.size(); i++) {
            List<QaEndpointHit> hits = cmd.scenarios().get(i).endpoints();
            if (hits != null && !hits.isEmpty()) {
                withCalls.add(new ScenarioHits(scenarios.get(i).testKey(), hits));
            }
        }
        endpointInventory.recordHits(summary.id(), summary.startedAt(), withCalls);
    }

    private void updateTestCases(QaRunSummary summary, List<QaScenario> scenarios, boolean replacement) {
        if (scenarios.isEmpty()) {
            return;
        }
        List<String> keys = scenarios.stream().map(QaScenario::testKey).distinct().toList();
        Map<String, QaTestCase> existing = testCases.findByKeys(summary.workspace(), summary.environment(), keys).stream()
                .collect(Collectors.toMap(QaTestCase::testKey, Function.identity(), (a, b) -> a));
        List<QaTestCase> changed = QaTestCaseAggregator.apply(summary, scenarios, replacement, existing,
                () -> UUID.randomUUID().toString());
        if (!changed.isEmpty()) {
            testCases.saveAll(changed);
        }
    }

    private static QaScenario toScenario(QaRunCommand.ScenarioCommand s) {
        String message = s.failureMessage();
        if (message != null && message.length() > QaConstants.MAX_FAILURE_MESSAGE) {
            message = message.substring(0, QaConstants.MAX_FAILURE_MESSAGE);
        }
        return QaScenarioKeys.complete(new QaScenario(s.feature(), s.name(),
                s.tags() == null ? List.of() : List.copyOf(s.tags()), s.pilotId(), s.status(), s.durationMs(), message,
                blankToNull(s.tcId()), blankToNull(s.testKey()), blankToNull(s.app()), blankToNull(s.module()),
                blankToNull(s.subModule()), s.evidence()));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return blank(value) ? null : value;
    }
}
