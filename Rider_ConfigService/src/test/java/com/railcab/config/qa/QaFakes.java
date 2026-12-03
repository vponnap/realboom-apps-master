package com.railcab.config.qa;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.railcab.config.qa.domain.QaBuildRequest;
import com.railcab.config.qa.application.QaEndpointService;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentRepository;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaEndpointRepository;
import com.railcab.config.qa.domain.QaEndpointSlice;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaFacetRow;
import com.railcab.config.qa.domain.QaJenkinsGateway;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaStatusCounts;
import com.railcab.config.qa.domain.QaStudioAudit;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaStudioCaseRepository;
import com.railcab.config.qa.domain.QaStudioSlice;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseFilter;
import com.railcab.config.qa.domain.QaTestCaseRepository;
import com.railcab.config.qa.domain.QaTestCaseSlice;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaTestSetRepository;
import com.railcab.config.qa.domain.QaTriggerUnavailableException;

/** In-memory ports for the use-case tests. They follow the contracts of the real adapters. */
final class QaFakes {

    private QaFakes() {
    }

    /** Runs in memory. */
    static final class Runs implements QaRunRepository {
        final List<QaRun> store = new ArrayList<>();

        @Override
        public void save(QaRun run) {
            store.removeIf(r -> r.summary().id().equals(run.summary().id()));
            store.add(run);
        }

        @Override
        public Optional<QaRunSummary> findByBuild(String environment, String job, int build, String workspace) {
            return store.stream().map(QaRun::summary).filter(s -> s.environment().equals(environment)
                    && s.jenkinsJob().equals(job) && s.jenkinsBuildNumber() == build && s.workspace().equals(workspace))
                    .findFirst();
        }

        @Override
        public Optional<QaRunSummary> findAnyByBuild(String environment, String job, int build) {
            return store.stream().map(QaRun::summary).filter(s -> s.environment().equals(environment)
                    && s.jenkinsJob().equals(job) && s.jenkinsBuildNumber() == build).findFirst();
        }

        List<QaRunSummary> matching(QaRunFilter f) {
            return store.stream().map(QaRun::summary)
                    .filter(s -> f.environment() == null || s.environment().equals(f.environment()))
                    .filter(s -> f.workspace() == null || s.workspace().equals(f.workspace()))
                    .filter(s -> f.suite() == null || s.suite().equals(f.suite()))
                    .filter(s -> f.release() == null || s.release().equals(f.release()))
                    .filter(s -> f.from() == null || !s.startedAt().isBefore(f.from()))
                    .filter(s -> f.to() == null || s.startedAt().isBefore(f.to()))
                    .sorted(Comparator.comparing(QaRunSummary::startedAt).reversed().thenComparing(QaRunSummary::id)).toList();
        }

        @Override
        public List<QaRunSummary> findSummaries(QaRunFilter filter, int page, int size) {
            return matching(filter).stream().skip((long) page * size).limit(size).toList();
        }

        @Override
        public long count(QaRunFilter filter) {
            return matching(filter).size();
        }

        @Override
        public List<QaRunSummary> findRecent(QaRunFilter filter, int limit) {
            return matching(filter).stream().limit(limit).toList();
        }

        @Override
        public List<QaRunSummary> findRecentByTestSets(Collection<String> ids, int limit) {
            return matching(QaRunFilter.all()).stream().filter(s -> s.testSetId() != null && ids.contains(s.testSetId()))
                    .limit(limit).toList();
        }

        @Override
        public Optional<QaRun> findById(String id) {
            return store.stream().filter(r -> r.summary().id().equals(id)).findFirst();
        }
    }

    /** Test case aggregates in memory. */
    static final class TestCases implements QaTestCaseRepository {
        final Map<String, QaTestCase> store = new LinkedHashMap<>();

        @Override
        public List<QaTestCase> findByKeys(String workspace, String environment, Collection<String> testKeys) {
            return store.values().stream().filter(c -> c.workspace().equals(workspace) && c.environment().equals(environment)
                    && testKeys.contains(c.testKey())).toList();
        }

        @Override
        public void saveAll(Collection<QaTestCase> testCases) {
            testCases.forEach(c -> store.put(c.id(), c));
        }

        @Override
        public List<QaTestCase> findByKeysInWorkspace(String workspace, Collection<String> testKeys) {
            return store.values().stream().filter(c -> c.workspace().equals(workspace) && testKeys.contains(c.testKey())).toList();
        }

        @Override
        public Optional<QaTestCase> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean deleteById(String id) {
            return store.remove(id) != null;
        }

        private List<QaTestCase> matching(QaTestCaseFilter f, boolean withStatus) {
            String q = f.q() == null ? null : f.q().toLowerCase(Locale.ROOT);
            return store.values().stream().filter(c -> c.workspace().equals(f.workspace()))
                    .filter(c -> f.environment() == null || c.environment().equals(f.environment()))
                    .filter(c -> f.suite() == null || c.suites().contains(f.suite()))
                    .filter(c -> f.module() == null || c.module().equals(f.module()))
                    .filter(c -> f.subModule() == null || c.subModule().equals(f.subModule()))
                    .filter(c -> !withStatus || f.status() == null || c.latestStatus().equals(f.status()))
                    .filter(c -> f.release() == null || c.lastRelease().equals(f.release()))
                    .filter(c -> f.from() == null || !c.lastRunAt().isBefore(f.from()))
                    .filter(c -> f.to() == null || c.lastRunAt().isBefore(f.to()))
                    .filter(c -> q == null || c.name().toLowerCase(Locale.ROOT).contains(q)
                            || c.testKey().toLowerCase(Locale.ROOT).contains(q)
                            || (c.tcId() != null && c.tcId().toLowerCase(Locale.ROOT).contains(q)))
                    .sorted(Comparator.comparing(QaTestCase::lastRunAt).reversed().thenComparing(QaTestCase::id)).toList();
        }

        @Override
        public QaTestCaseSlice search(QaTestCaseFilter filter, int page, int size) {
            List<QaTestCase> all = matching(filter, true);
            return new QaTestCaseSlice(all.stream().skip((long) page * size).limit(size).toList(), all.size());
        }

        @Override
        public QaStatusCounts counts(QaTestCaseFilter filter) {
            List<QaTestCase> all = matching(filter, false);
            return new QaStatusCounts(all.stream().filter(c -> c.latestStatus().equals("PASSED")).count(),
                    all.stream().filter(c -> c.latestStatus().equals("FAILED")).count(),
                    all.stream().filter(c -> c.latestStatus().equals("SKIPPED")).count());
        }

        @Override
        public List<QaTestCase> findForAnalysis(QaTestCaseFilter filter, int limit) {
            return matching(filter, true).stream().limit(limit).toList();
        }

        @Override
        public List<QaFacetRow> findFacetRows(String workspace, int limit) {
            return store.values().stream().filter(c -> c.workspace().equals(workspace)).limit(limit)
                    .map(c -> new QaFacetRow(c.module(), c.subModule(), c.environment())).toList();
        }
    }

    /** Documents in memory, listed like the real adapters: most recently updated first, then by name. */
    static final class Documents implements QaDocumentRepository {
        final Map<String, QaDocument> store = new LinkedHashMap<>();

        @Override
        public void save(QaDocument document) {
            store.put(document.name(), document);
        }

        @Override
        public Optional<QaDocument> findByName(String name) {
            return Optional.ofNullable(store.get(name));
        }

        @Override
        public List<QaDocumentInfo> findInfos(String category, int limit) {
            return store.values().stream().filter(d -> category == null || d.category().equals(category))
                    .sorted(Comparator.comparing(QaDocument::updatedAt).reversed().thenComparing(QaDocument::name)).limit(limit)
                    .map(d -> new QaDocumentInfo(d.name(), d.title(), d.updatedAt(), d.sizeBytes(), d.category(), d.module())).toList();
        }

        @Override
        public boolean deleteByName(String name) {
            return store.remove(name) != null;
        }
    }

    /** Endpoint inventory in memory, ordered like the real adapters. */
    static final class Endpoints implements QaEndpointRepository {
        final Map<String, QaEndpoint> store = new LinkedHashMap<>();

        private List<QaEndpoint> sorted(QaEndpointFilter f) {
            String q = f.q() == null ? null : f.q().toLowerCase(Locale.ROOT);
            return store.values().stream()
                    .filter(e -> f.module() == null || e.module().equals(f.module()))
                    .filter(e -> f.subModule() == null || e.subModule().equals(f.subModule()))
                    .filter(e -> f.method() == null || e.method().equals(f.method()))
                    .filter(e -> f.tested() == null || e.tested() == f.tested())
                    .filter(e -> f.documented() == null || e.documented() == f.documented())
                    .filter(e -> q == null || e.path().toLowerCase(Locale.ROOT).contains(q) || e.module().toLowerCase(Locale.ROOT).contains(q)
                            || e.subModule().toLowerCase(Locale.ROOT).contains(q)
                            || (e.privilegeName() != null && e.privilegeName().toLowerCase(Locale.ROOT).contains(q)))
                    .sorted(Comparator.comparing(QaEndpoint::module).thenComparing(QaEndpoint::subModule)
                            .thenComparing(QaEndpoint::path).thenComparing(QaEndpoint::method).thenComparing(QaEndpoint::id))
                    .toList();
        }

        @Override
        public List<QaEndpoint> findAll(int limit) {
            return sorted(QaEndpointFilter.all()).stream().limit(limit).toList();
        }

        @Override
        public void saveAll(Collection<QaEndpoint> endpoints) {
            endpoints.forEach(e -> store.put(e.id(), e));
        }

        @Override
        public void deleteAllById(Collection<String> ids) {
            ids.forEach(store::remove);
        }

        @Override
        public Optional<QaEndpoint> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public QaEndpointSlice search(QaEndpointFilter filter, int page, int size) {
            List<QaEndpoint> all = sorted(filter);
            return new QaEndpointSlice(all.stream().skip((long) page * size).limit(size).toList(), all.size());
        }
    }

    /** An endpoint inventory nobody looks at, for tests of other things. */
    static QaEndpointService endpoints() {
        return new QaEndpointService(new Endpoints(), new TestCases(), Clock.systemUTC());
    }

    /** Studio cases in memory: numbers come from a counter that only goes up, versions are checked like the real adapters. */
    static final class Studio implements QaStudioCaseRepository {
        final Map<String, QaStudioCase> store = new LinkedHashMap<>();
        int counter;
        RuntimeException failOnCreate;

        @Override
        public QaStudioCase create(QaStudioCase template) {
            if (failOnCreate != null) {
                throw failOnCreate;
            }
            QaStudioCase saved = copy(template.withNumber(++counter), 0L);
            store.put(saved.id(), saved);
            return saved;
        }

        @Override
        public QaStudioCase update(QaStudioCase changed) {
            QaStudioCase current = store.get(changed.id());
            if (current == null || !current.version().equals(changed.version())) {
                throw new QaConflictException(QaConstants.MESSAGE_STUDIO_CHANGED);
            }
            QaStudioCase saved = copy(changed, changed.version() + 1);
            store.put(saved.id(), saved);
            return saved;
        }

        private static QaStudioCase copy(QaStudioCase c, Long version) {
            return new QaStudioCase(c.id(), c.number(), c.name(), c.description(), c.module(), c.subModule(), c.suite(), c.enabled(),
                    c.auth(), c.method(), c.path(), c.query(), c.headers(), c.body(), c.assertions(), version, c.createdBy(),
                    c.createdAt(), c.updatedBy(), c.updatedAt());
        }

        @Override
        public Optional<QaStudioCase> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        private List<QaStudioCase> matching(QaStudioCaseFilter f) {
            String q = f.q() == null ? null : f.q().toLowerCase(Locale.ROOT);
            return store.values().stream().filter(c -> f.module() == null || c.module().equals(f.module()))
                    .filter(c -> f.subModule() == null || c.subModule().equals(f.subModule()))
                    .filter(c -> f.suite() == null || c.suite().equals(f.suite()))
                    .filter(c -> f.enabled() == null || c.enabled() == f.enabled())
                    .filter(c -> q == null || c.name().toLowerCase(Locale.ROOT).contains(q) || c.path().toLowerCase(Locale.ROOT).contains(q)
                            || c.tcId().toLowerCase(Locale.ROOT).equals(q))
                    .sorted(Comparator.comparingInt(QaStudioCase::number)).toList();
        }

        @Override
        public QaStudioSlice search(QaStudioCaseFilter filter, int page, int size) {
            List<QaStudioCase> all = matching(filter);
            return new QaStudioSlice(all.stream().skip((long) page * size).limit(size).toList(), all.size());
        }

        @Override
        public List<QaStudioCase> findEnabled(int limit) {
            return matching(QaStudioCaseFilter.all()).stream().filter(QaStudioCase::enabled).limit(limit).toList();
        }

        @Override
        public boolean deleteById(String id) {
            return store.remove(id) != null;
        }
    }

    /** Collects the audit events. */
    static final class Audit implements QaStudioAudit {
        record Event(Action action, String userId, QaStudioCase before, QaStudioCase after) {
        }

        final List<Event> events = new ArrayList<>();

        @Override
        public void record(Action action, String userId, QaStudioCase before, QaStudioCase after) {
            events.add(new Event(action, userId, before, after));
        }
    }

    /** Test sets in memory, with the version and name rules of the real adapters. */
    static final class TestSets implements QaTestSetRepository {
        final Map<String, QaTestSet> store = new LinkedHashMap<>();

        @Override
        public QaTestSet save(QaTestSet t) {
            QaTestSet current = store.get(t.id());
            if (store.values().stream().anyMatch(o -> o.name().equals(t.name()) && !o.id().equals(t.id()))) {
                throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_NAME_TAKEN);
            }
            if (t.version() == null ? current != null : current == null || !current.version().equals(t.version())) {
                throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_CHANGED);
            }
            QaTestSet saved = new QaTestSet(t.id(), t.name(), t.workspace(), t.suite(), t.tagExpression(), t.description(),
                    t.createdBy(), t.createdAt(), t.updatedAt(), t.version() == null ? 0L : t.version() + 1);
            store.put(saved.id(), saved);
            return saved;
        }

        @Override
        public Optional<QaTestSet> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<QaTestSet> findByName(String name) {
            return store.values().stream().filter(t -> t.name().equals(name)).findFirst();
        }

        @Override
        public List<QaTestSet> findAll(int limit) {
            return store.values().stream().sorted(Comparator.comparing(QaTestSet::name)).limit(limit).toList();
        }

        @Override
        public boolean deleteById(String id) {
            return store.remove(id) != null;
        }
    }

    /** Jenkins double: records what it was asked to start. */
    static final class Jenkins implements QaJenkinsGateway {
        boolean enabled = true;
        String queueUrl = "https://jenkins.example/queue/item/9/";
        RuntimeException failure;
        final List<QaBuildRequest> started = new ArrayList<>();

        @Override
        public boolean enabled() {
            return enabled;
        }

        @Override
        public Optional<String> start(QaBuildRequest request) {
            if (failure != null) {
                throw failure;
            }
            started.add(request);
            return Optional.ofNullable(queueUrl);
        }

        static Jenkins failing() {
            Jenkins j = new Jenkins();
            j.failure = new QaTriggerUnavailableException("down");
            return j;
        }
    }
}
