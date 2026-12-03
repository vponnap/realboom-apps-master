package com.railcab.searchsync.adapter.out.elasticsearch;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.MgetResponse;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import co.elastic.clients.elasticsearch.core.bulk.OperationType;
import co.elastic.clients.elasticsearch.core.mget.MultiGetResponseItem;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.JsonData;
import com.railcab.searchsync.domain.error.FatalIndexException;
import com.railcab.searchsync.domain.error.TransientIndexException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.index.BulkOutcome;
import com.railcab.searchsync.domain.index.ScannedDocument;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.rules.RetryPolicy;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;

/**
 * Elasticsearch implementation of the index port, over the {@link ElasticsearchClient} that Spring Boot configures from
 * {@code spring.elasticsearch.*} (the same properties and client as Rider_SearchAPI). Index creation goes through Spring
 * Data so the mapping is generated from {@link ElasticsearchStoredDocument}, exactly as SearchAPI's
 * {@code createWithMapping()} does.
 */
public final class ElasticsearchIndexGateway implements SearchIndexGateway {

    private final ElasticsearchClient client;
    private final ElasticsearchOperations operations;
    private final java.util.Set<String> tenantMappings = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public ElasticsearchIndexGateway(ElasticsearchClient client, ElasticsearchOperations operations) {
        this.client = client;
        this.operations = operations;
    }

    @Override
    public boolean exists(String name) {
        return call(() -> client.indices().exists(e -> e.index(name)).value());
    }

    @Override
    public List<String> concreteIndices(String name) {
        return call(() -> {
            try {
                return new ArrayList<>(client.indices().get(g -> g.index(name)).indices().keySet());
            } catch (ElasticsearchException e) {
                if (e.status() == 404) {
                    return List.<String>of();
                }
                throw e;
            }
        });
    }

    @Override
    public void create(String index, int shards, int replicas) {
        call(() -> {
            IndexOperations indexOps = operations.indexOps(IndexCoordinates.of(index));
            Document mapping = operations.indexOps(ElasticsearchStoredDocument.class).createMapping();
            Map<String, Object> settings = new HashMap<>();
            if (shards >= 0) {
                settings.put(ElasticsearchFields.NUMBER_OF_SHARDS, shards);
            }
            if (replicas >= 0) {
                settings.put(ElasticsearchFields.NUMBER_OF_REPLICAS, replicas);
            }
            try {
                indexOps.create(settings, mapping);
            } catch (RuntimeException e) {
                // Two runs can both see no index and both create it; the loser's "already exists" is the state we wanted.
                if (!indexOps.exists()) {
                    throw e;
                }
            }
            return null;
        });
    }

    @Override
    public BulkOutcome bulk(String index, List<BulkAction> actions) {
        ensureTenantMapping(index);
        BulkRequest.Builder request = new BulkRequest.Builder().index(index);
        for (BulkAction action : actions) {
            request.operations(toOperation(action));
        }
        BulkResponse response = call(() -> client.bulk(request.build()));
        if (!response.errors()) {
            return BulkOutcome.success();
        }
        List<BulkOutcome.ItemFailure> failures = new ArrayList<>();
        for (BulkResponseItem item : response.items()) {
            if (isFailure(item)) {
                failures.add(new BulkOutcome.ItemFailure(item.id(), item.status(),
                        item.error() == null ? "" : item.error().type(), item.error() == null ? "" : item.error().reason()));
            }
        }
        return new BulkOutcome(failures);
    }

    @Override
    public void refresh(String index) {
        call(() -> client.indices().refresh(r -> r.index(index)));
    }

    @Override
    public long count(String index, String model, String ownerKey) {
        return call(() -> client.count(c -> c.index(index).query(scope(model, ownerKey))).count());
    }

    @Override
    public List<ScannedDocument> scan(String index, String model, String ownerKey, String afterModelKey, int size) {
        int pageSize = Math.min(Math.max(size, 1), ElasticsearchFields.MAX_PAGE);
        SearchResponse<JsonData> response = call(() -> client.search(s -> {
            s.index(index).size(pageSize).query(scope(model, ownerKey)).trackTotalHits(t -> t.enabled(false))
                    .sort(o -> o.field(f -> f.field(ElasticsearchFields.MODEL_KEY).order(SortOrder.Asc)))
                    .source(src -> src.filter(f -> f.includes(ElasticsearchFields.MODEL, ElasticsearchFields.MODEL_KEY,
                            ElasticsearchFields.OWNER_KEY)));
            if (afterModelKey != null) {
                s.searchAfter(FieldValue.of(afterModelKey));
            }
            return s;
        }, JsonData.class));
        List<ScannedDocument> documents = new ArrayList<>();
        for (Hit<JsonData> hit : response.hits().hits()) {
            Map<?, ?> source = hit.source() == null ? Map.of() : hit.source().to(Map.class);
            documents.add(new ScannedDocument(hit.id(), text(source.get(ElasticsearchFields.MODEL)),
                    text(source.get(ElasticsearchFields.MODEL_KEY)), text(source.get(ElasticsearchFields.OWNER_KEY))));
        }
        return documents;
    }

    @Override
    public Map<String, Map<String, Object>> sources(String index, Collection<String> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        MgetResponse<JsonData> response = call(() -> client.mget(m -> m.index(index).ids(new ArrayList<>(ids)), JsonData.class));
        Map<String, Map<String, Object>> found = new LinkedHashMap<>();
        for (MultiGetResponseItem<JsonData> item : response.docs()) {
            if (item.isResult() && item.result().found() && item.result().source() != null) {
                @SuppressWarnings("unchecked")
                Map<String, Object> source = item.result().source().to(Map.class);
                found.put(item.result().id(), source);
            }
        }
        return found;
    }

    private static BulkOperation toOperation(BulkAction action) {
        return switch (action.type()) {
            case INDEX -> BulkOperation.of(b -> b.index(i -> i.id(action.id()).document(JsonData.fromJson(action.source()))));
            case MERGE -> BulkOperation.of(b -> b.update(u -> u.id(action.id())
                    .action(a -> a.doc(JsonData.fromJson(action.source())).docAsUpsert(true))));
            case DELETE -> BulkOperation.of(b -> b.delete(d -> d.id(action.id())));
        };
    }

    private static boolean isFailure(BulkResponseItem item) {
        if (item.status() < 300) {
            return false;
        }
        // Deleting what is already gone is the state a delete wants.
        return !(item.operationType() == OperationType.Delete && item.status() == 404);
    }

    private static Query scope(String model, String ownerKey) {
        BoolQuery.Builder bool = new BoolQuery.Builder()
                .filter(f -> f.term(t -> t.field(ElasticsearchFields.MODEL).value(model)));
        if (ownerKey != null) {
            bool.filter(f -> f.term(t -> t.field(ElasticsearchFields.OWNER_KEY).value(ownerKey)));
        }
        return Query.of(q -> q.bool(bool.build()));
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    /** Runs a client call and maps its failures to the port's transient/fatal exceptions. */
    private static <T> T call(IoSupplier<T> supplier) {
        try {
            return supplier.get();
        } catch (ElasticsearchException e) {
            throw classify(e.status(), e);
        } catch (IOException e) {
            throw new TransientIndexException(0, "Elasticsearch I/O failure: " + e.getMessage(), e);
        } catch (org.springframework.dao.DataAccessResourceFailureException e) {
            throw new TransientIndexException(0, "Elasticsearch I/O failure: " + e.getMessage(), e);
        } catch (TransientIndexException | FatalIndexException e) {
            throw e;
        } catch (RuntimeException e) {
            Throwable cause = e.getCause();
            if (cause instanceof IOException) {
                throw new TransientIndexException(0, "Elasticsearch I/O failure: " + cause.getMessage(), e);
            }
            int status = statusOf(e);
            if (status > 0) {
                throw classify(status, e);
            }
            throw e;
        }
    }

    private static RuntimeException classify(int status, Throwable cause) {
        if (RetryPolicy.isTransientStatus(status)) {
            return new TransientIndexException(status, "Elasticsearch answered " + status + ": " + cause.getMessage(), cause);
        }
        return new FatalIndexException(status, "Elasticsearch answered " + status + ": " + cause.getMessage(), cause);
    }

    /** Spring Data wraps client errors; read the status out of the message-less cases it exposes. */
    private static int statusOf(RuntimeException e) {
        Throwable cause = e.getCause();
        if (cause instanceof ElasticsearchException ee) {
            return ee.status();
        }
        return 0;
    }

    @FunctionalInterface
    private interface IoSupplier<T> {
        T get() throws IOException;
    }

    private void ensureTenantMapping(String index) {
        if (tenantMappings.contains(index)) {
            return;
        }
        synchronized (tenantMappings) {
            if (!tenantMappings.contains(index)) {
                call(() -> {
                    operations.indexOps(IndexCoordinates.of(index)).putMapping(Document.from(
                            Map.of("properties", Map.of("tenantId", Map.of("type", "keyword")))));
                    return true;
                });
                tenantMappings.add(index);
            }
        }
    }
}
