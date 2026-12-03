package com.railcab.searchsync.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.searchsync.domain.error.FatalIndexException;
import com.railcab.searchsync.domain.error.TransientIndexException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.index.BulkOutcome;
import com.railcab.searchsync.domain.index.ScannedDocument;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** An in-memory index for application tests, with scripted failures and a record of every request. */
public class FakeSearchIndex implements SearchIndexGateway {

    private static final ObjectMapper JSON = new ObjectMapper();

    public final Map<String, Map<String, Object>> documents = new TreeMap<>();
    public final Set<String> indices = new HashSet<>();
    public final Set<String> created = new HashSet<>();
    public final List<List<BulkAction>> requests = new ArrayList<>();
    public final List<String> events = new ArrayList<>();
    /** Request-level failures to throw on the next bulk requests (status codes), consumed in order. */
    public final Deque<Integer> requestFailures = new ArrayDeque<>();
    /** Item-level failures: id to statuses to answer on successive attempts (consumed one per attempt). */
    public final Map<String, Deque<Integer>> itemFailures = new LinkedHashMap<>();
    public List<String> concrete = List.of("railcab-search");
    public boolean refreshed;

    @Override
    public boolean exists(String name) {
        return indices.contains(name);
    }

    @Override
    public List<String> concreteIndices(String name) {
        return concrete;
    }

    @Override
    public void create(String index, int shards, int replicas) {
        indices.add(index);
        created.add(index);
        events.add("create:" + index);
    }

    @Override
    public BulkOutcome bulk(String index, List<BulkAction> actions) {
        requests.add(List.copyOf(actions));
        Integer failure = requestFailures.poll();
        if (failure != null) {
            if (failure == 429 || failure == 503 || failure == 0) {
                throw new TransientIndexException(failure, "scripted " + failure, null);
            }
            throw new FatalIndexException(failure, "scripted " + failure, null);
        }
        List<BulkOutcome.ItemFailure> failures = new ArrayList<>();
        for (BulkAction action : actions) {
            Deque<Integer> script = itemFailures.get(action.id());
            Integer status = script == null ? null : script.poll();
            if (status != null) {
                failures.add(new BulkOutcome.ItemFailure(action.id(), status, "scripted", "scripted item failure " + status));
                continue;
            }
            apply(action);
        }
        return new BulkOutcome(failures);
    }

    private void apply(BulkAction action) {
        switch (action.type()) {
            case INDEX -> documents.put(action.id(), parse(action.source()));
            case MERGE -> {
                Map<String, Object> merged = new LinkedHashMap<>(documents.getOrDefault(action.id(), Map.of()));
                parse(action.source()).forEach((k, v) -> {
                    if (v == null) {
                        merged.remove(k);
                    } else {
                        merged.put(k, v);
                    }
                });
                documents.put(action.id(), merged);
            }
            case DELETE -> documents.remove(action.id());
        }
    }

    private static Map<String, Object> parse(String source) {
        try {
            return JSON.readValue(source, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void refresh(String index) {
        refreshed = true;
        events.add("refresh");
    }

    @Override
    public long count(String index, String model, String ownerKey) {
        return documents.values().stream().filter(d -> model.equals(d.get("model")))
                .filter(d -> ownerKey == null || ownerKey.equals(d.get("ownerKey"))).count();
    }

    @Override
    public List<ScannedDocument> scan(String index, String model, String ownerKey, String after, int size) {
        return documents.entrySet().stream()
                .filter(e -> model.equals(e.getValue().get("model")))
                .filter(e -> ownerKey == null || ownerKey.equals(e.getValue().get("ownerKey")))
                .filter(e -> after == null || String.valueOf(e.getValue().get("modelKey")).compareTo(after) > 0)
                .sorted(Comparator.comparing(e -> String.valueOf(e.getValue().get("modelKey"))))
                .limit(size)
                .map(e -> new ScannedDocument(e.getKey(), (String) e.getValue().get("model"), (String) e.getValue().get("modelKey"),
                        (String) e.getValue().get("ownerKey")))
                .toList();
    }

    @Override
    public Map<String, Map<String, Object>> sources(String index, Collection<String> ids) {
        Map<String, Map<String, Object>> found = new LinkedHashMap<>();
        ids.forEach(id -> {
            if (documents.containsKey(id)) {
                found.put(id, documents.get(id));
            }
        });
        return found;
    }

    /** Puts a document straight into the index (as if SearchAPI had written it). */
    public void seed(String id, String model, String modelKey, String ownerKey) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("model", model);
        doc.put("modelKey", modelKey);
        if (ownerKey != null) {
            doc.put("ownerKey", ownerKey);
        }
        documents.put(id, doc);
    }
}
