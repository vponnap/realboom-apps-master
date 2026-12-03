package com.railcab.config.qa.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.railcab.config.qa.application.QaDashboardModels.ModuleFacet;
import com.railcab.config.qa.application.QaEndpointModels.Coverage;
import com.railcab.config.qa.application.QaEndpointModels.Detail;
import com.railcab.config.qa.application.QaEndpointModels.EndpointPage;
import com.railcab.config.qa.application.QaEndpointModels.Filters;
import com.railcab.config.qa.application.QaEndpointModels.Item;
import com.railcab.config.qa.application.QaEndpointModels.SyncResult;
import com.railcab.config.qa.application.QaEndpointModels.TestRef;
import com.railcab.config.qa.domain.QaCatalogEntry;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointAggregator;
import com.railcab.config.qa.domain.QaEndpointAggregator.ScenarioHits;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaEndpointMatcher;
import com.railcab.config.qa.domain.QaEndpointNotFoundException;
import com.railcab.config.qa.domain.QaEndpointRepository;
import com.railcab.config.qa.domain.QaEndpointSlice;
import com.railcab.config.qa.domain.QaEndpointSyncValidator;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseRepository;
import com.railcab.config.qa.domain.QaValidationException;

/**
 * Use cases of the API endpoint inventory: sync the gateway privilege catalog, record the calls of a run, and read the
 * inventory (coverage, table, one endpoint, filters, export). Platform-wide data.
 */
@Service
public class QaEndpointService {

    private final QaEndpointRepository endpoints;
    private final QaTestCaseRepository testCases;
    private final Clock clock;

    public QaEndpointService(QaEndpointRepository endpoints, QaTestCaseRepository testCases, Clock clock) {
        this.endpoints = endpoints;
        this.testCases = testCases;
        this.clock = clock;
    }

    /**
     * Brings the inventory in line with the catalog. An entry becomes (or stays) a documented row per method; a documented
     * row that is no longer in the catalog becomes undocumented (never deleted, so its history stays); an undocumented row
     * that the catalog now covers is merged into the catalog row. The hit history of existing rows is never touched.
     *
     * @param source  where the catalog came from, for the log
     * @param entries the whole catalog
     * @throws QaValidationException when the request is invalid
     */
    public SyncResult sync(String source, List<QaCatalogEntry> entries) {
        QaEndpointSyncValidator.validate(source, entries);
        Instant now = clock.instant();
        List<QaEndpoint> stored = endpoints.findAll(QaConstants.MAX_ENDPOINT_ROWS);
        Map<String, QaEndpoint> byKey = stored.stream().collect(Collectors.toMap(QaEndpoint::key, Function.identity(), (a, b) -> a));
        Map<String, QaEndpoint> changed = new LinkedHashMap<>();
        Set<String> incoming = new LinkedHashSet<>();
        int created = 0;
        int updated = 0;
        for (QaCatalogEntry entry : entries) {
            for (String method : entry.methods()) {
                String key = QaEndpoint.key(method, entry.path());
                if (!incoming.add(key)) {
                    continue;
                }
                QaEndpoint current = byKey.get(key);
                QaEndpoint row = current == null
                        ? new QaEndpoint(UUID.randomUUID().toString(), method, entry.path(), null, null, null, "", "", null, null,
                                true, 0, 0, null, null, List.of(), now, now)
                        : current;
                changed.put(row.id(), row.withCatalog(entry.privilegeName(), entry.privilegeId(), entry.service(),
                        orDefault(entry.module(), QaConstants.UNDOCUMENTED_MODULE), orDefault(entry.subModule(),
                                QaConstants.UNKNOWN_SUB_MODULE), entry.operation(), entry.description(), now));
                if (current == null) {
                    created++;
                } else {
                    updated++;
                }
            }
        }
        int retired = 0;
        Set<String> retiredIds = new HashSet<>();
        for (QaEndpoint row : stored) {
            if (row.documented() && !incoming.contains(row.key())) {
                changed.put(row.id(), row.retired());
                retiredIds.add(row.id());
                retired++;
            }
        }
        int merged = mergeUndocumented(stored, retiredIds, changed);
        if (!changed.isEmpty()) {
            endpoints.saveAll(changed.values());
        }
        return new SyncResult(incoming.size(), created, updated, retired, merged, now);
    }

    /**
     * Records the calls the scenarios of a newly recorded run made. The caller does not call this for a replaced upload,
     * so a run is never counted twice.
     *
     * @param runId        the run
     * @param runStartedAt when it started
     * @param scenarios    the scenarios that made calls
     */
    public void recordHits(String runId, Instant runStartedAt, List<ScenarioHits> scenarios) {
        if (scenarios.isEmpty()) {
            return;
        }
        List<QaEndpoint> changed = QaEndpointAggregator.apply(runId, runStartedAt, scenarios,
                endpoints.findAll(QaConstants.MAX_ENDPOINT_ROWS), () -> UUID.randomUUID().toString(), clock.instant());
        if (!changed.isEmpty()) {
            endpoints.saveAll(changed);
        }
    }

    /**
     * One page of the inventory with the overall coverage.
     *
     * @param filter the checked filter
     * @param page   zero-based page
     * @param size   requested size, clamped to 1..50
     */
    public EndpointPage search(QaEndpointFilter filter, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), QaConstants.MAX_PAGE_SIZE);
        QaEndpointSlice slice = endpoints.search(filter, safePage, safeSize);
        int totalPages = (int) Math.ceil(slice.totalElements() / (double) safeSize);
        return new EndpointPage(coverage(), slice.items().stream().map(QaEndpointService::item).toList(), safePage, safeSize,
                slice.totalElements(), totalPages);
    }

    /** The filtered rows for a file export, at most {@link QaConstants#MAX_EXPORT_ROWS}. */
    public List<Item> exportRows(QaEndpointFilter filter) {
        return endpoints.search(filter, 0, QaConstants.MAX_EXPORT_ROWS).items().stream().map(QaEndpointService::item).toList();
    }

    /** @throws QaEndpointNotFoundException when no endpoint has this id */
    public Detail get(String id) {
        QaEndpoint e = endpoints.findById(id).orElseThrow(QaEndpointNotFoundException::new);
        Map<String, QaTestCase> newestByKey = new HashMap<>();
        if (!e.mappedTestKeys().isEmpty()) {
            for (QaTestCase c : testCases.findByKeysInWorkspace(QaConstants.WORKSPACE_API, e.mappedTestKeys())) {
                newestByKey.merge(c.testKey(), c, (a, b) -> a.lastRunAt().isBefore(b.lastRunAt()) ? b : a);
            }
        }
        List<TestRef> tests = e.mappedTestKeys().stream().map(newestByKey::get).filter(c -> c != null)
                .map(c -> new TestRef(c.id(), c.tcId(), c.testKey(), c.name(), c.latestStatus(), c.lastRunAt())).toList();
        return new Detail(e.id(), e.method(), e.path(), e.privilegeName(), e.module(), e.subModule(), e.documented(),
                e.hitCount(), e.callCount(), e.lastHitAt(), e.mappedTestKeys(), e.mappedTestKeys().size(), e.description(),
                e.operation(), tests);
    }

    /** Modules with their sub-modules and the methods in use, for the filter bar. */
    public Filters filters() {
        Map<String, TreeSet<String>> modules = new TreeMap<>();
        Set<String> methods = new HashSet<>();
        for (QaEndpoint e : endpoints.findAll(QaConstants.MAX_ENDPOINT_ROWS)) {
            modules.computeIfAbsent(e.module(), k -> new TreeSet<>()).add(e.subModule());
            methods.add(e.method());
        }
        return new Filters(modules.entrySet().stream().map(m -> new ModuleFacet(m.getKey(), List.copyOf(m.getValue()))).toList(),
                QaConstants.METHOD_ORDER.stream().filter(methods::contains).toList());
    }

    private Coverage coverage() {
        List<QaEndpoint> all = endpoints.findAll(QaConstants.MAX_ENDPOINT_ROWS);
        List<QaEndpoint> documented = all.stream().filter(QaEndpoint::documented).toList();
        List<QaEndpoint> testedDocumented = documented.stream().filter(QaEndpoint::tested).toList();
        long tested = testedDocumented.size();
        double pct = documented.isEmpty() ? 0.0 : Math.round(tested * 1000.0 / documented.size()) / 10.0;
        Set<String> mapped = new HashSet<>();
        all.forEach(e -> mapped.addAll(e.mappedTestKeys()));
        Instant lastSynced = all.stream().map(QaEndpoint::syncedAt).filter(t -> t != null).max(Comparator.naturalOrder()).orElse(null);
        return new Coverage(documented.size(), tested, documented.size() - tested, pct,
                all.stream().filter(e -> !e.documented() && e.tested()).count(), all.size(),
                testedDocumented.stream().map(QaEndpoint::module).distinct().count(),
                testedDocumented.stream().map(e -> e.module() + "/" + e.subModule()).distinct().count(), mapped.size(), lastSynced);
    }

    /** Undocumented rows with calls that the new catalog covers are folded into the catalog row and removed. */
    private int mergeUndocumented(List<QaEndpoint> stored, Set<String> retiredIds, Map<String, QaEndpoint> changed) {
        List<QaEndpoint> documentedNow = changed.values().stream().filter(QaEndpoint::documented).toList();
        QaEndpointMatcher matcher = new QaEndpointMatcher(documentedNow);
        List<String> removed = new ArrayList<>();
        for (QaEndpoint row : stored) {
            if (row.documented() || retiredIds.contains(row.id()) || !row.tested()) {
                continue;
            }
            QaEndpoint target = matcher.find(row.method(), row.path()).orElse(null);
            if (target != null && !target.id().equals(row.id())) {
                QaEndpoint current = changed.getOrDefault(target.id(), target);
                changed.put(target.id(), current.mergedWith(row));
                changed.remove(row.id());
                removed.add(row.id());
            }
        }
        if (!removed.isEmpty()) {
            endpoints.deleteAllById(removed);
        }
        return removed.size();
    }

    private static Item item(QaEndpoint e) {
        return new Item(e.id(), e.method(), e.path(), e.privilegeName(), e.module(), e.subModule(), e.documented(),
                e.hitCount(), e.callCount(), e.lastHitAt(), e.mappedTestKeys(), e.mappedTestKeys().size());
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
