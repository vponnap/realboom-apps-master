package com.railcab.searchsync.adapter.out.mongo;

import com.mongodb.MongoException;
import com.mongodb.client.MongoCollection;
import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.error.SourceUnavailableException;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.job.SyncConstants;
import com.railcab.searchsync.domain.rules.Identifiers;
import com.railcab.searchsync.domain.rules.Values;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCapability;
import com.railcab.searchsync.domain.source.SourceCursor;
import com.railcab.searchsync.domain.source.SourceCursorReader;
import com.railcab.searchsync.domain.source.SourceReaderFactory;
import com.railcab.searchsync.domain.source.SourceRecord;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.bson.Document;
import org.bson.types.ObjectId;

/**
 * MongoDB source. Reads with keyset pagination: each page is a fresh query ordered by the key (or by updated-at then key),
 * restricted to documents strictly after the last one returned, so it never uses skip/offset, survives a restart, and holds
 * no cursor open between pages.
 */
public final class MongoSourceReaderFactory implements SourceReaderFactory {

    /** The {@code source.type} served by this factory. */
    public static final String TYPE = "mongodb";

    private static final Pattern OBJECT_ID = Pattern.compile("^[0-9a-fA-F]{24}$");

    private final MongoConnections connections;

    public MongoSourceReaderFactory(MongoConnections connections) {
        this.connections = connections;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Set<SourceCapability> capabilities() {
        return Set.of(SourceCapability.KEY_LOOKUP, SourceCapability.INDEX_CHECK, SourceCapability.UPDATED_AT_READ);
    }

    @Override
    public void validate(SourceSpec spec) {
        if (spec.usesQuery()) {
            throw new InvalidJobException("source.query is for jdbc sources; use source.where (a JSON filter) for MongoDB");
        }
        MongoFilters.collection(spec.entity(), SyncConstants.FIELD_SOURCE_ENTITY);
        if (spec.hasArchive()) {
            MongoFilters.collection(spec.archiveEntity(), SyncConstants.FIELD_SOURCE_ARCHIVE_ENTITY);
        }
        Identifiers.fieldPath(spec.key(), SyncConstants.FIELD_SOURCE_KEY);
        if (spec.tenant() != null) {
            Identifiers.fieldPath(spec.tenant(), SyncConstants.FIELD_SOURCE_TENANT);
        }
        if (spec.updatedAt() != null) {
            Identifiers.fieldPath(spec.updatedAt(), SyncConstants.FIELD_SOURCE_UPDATED_AT);
        }
        MongoFilters.staticFilter(spec.where());
    }

    @Override
    public SourceCursorReader open(SourceSpec spec, ReadRequest request) {
        return new MongoKeysetReader(collection(spec), spec, request);
    }

    @Override
    public String encodeKey(Object key) {
        return new Document(MongoConstants.KEY_ENVELOPE, key).toJson();
    }

    @Override
    public Object decodeKey(String encoded) {
        return Document.parse(encoded).get(MongoConstants.KEY_ENVELOPE);
    }

    @Override
    public Set<String> existingKeys(SourceSpec spec, Collection<String> keys) {
        List<Object> candidates = new ArrayList<>();
        for (String key : keys) {
            candidates.add(key);
            if (OBJECT_ID.matcher(key).matches()) {
                candidates.add(new ObjectId(key));
            }
            try {
                candidates.add(Long.parseLong(key));
            } catch (NumberFormatException ignored) {
                // not a numeric key
            }
        }
        Document filter = MongoFilters.staticFilter(spec.where());
        Document lookup = new Document(spec.key(), new Document(MongoConstants.OP_IN, candidates));
        Document query = filter.isEmpty() ? lookup : new Document(MongoConstants.OP_AND, List.of(filter, lookup));
        Set<String> found = new HashSet<>();
        try {
            for (Document doc : collection(spec).find(query).projection(new Document(spec.key(), MongoConstants.PROJECTION_INCLUDE))) {
                found.add(Values.keyText(Values.path(doc, spec.key())));
            }
        } catch (MongoException e) {
            throw new SourceUnavailableException("MongoDB key lookup failed on " + spec.entity() + ": " + e.getMessage(), e);
        }
        return found;
    }

    @Override
    public void verifyUpdatedAtIndex(SourceSpec spec) {
        try {
            for (Document index : collection(spec).listIndexes()) {
                Document keys = index.get(MongoConstants.INDEX_KEY, Document.class);
                boolean hidden = Boolean.TRUE.equals(index.getBoolean(MongoConstants.INDEX_HIDDEN));
                if (keys != null && !hidden && !index.containsKey(MongoConstants.INDEX_PARTIAL_FILTER)
                        && spec.updatedAt().equals(keys.keySet().iterator().next())) {
                    return;
                }
            }
        } catch (MongoException e) {
            throw new SourceUnavailableException("cannot list the indexes of " + spec.entity() + ": " + e.getMessage(), e);
        }
        throw new IllegalStateException("collection " + spec.entity() + " has no usable index starting with " + spec.updatedAt()
                + "; create {" + spec.updatedAt() + ":1, " + spec.key() + ":1} before running by updated-at (or set source.index-check: SKIP)");
    }

    private MongoCollection<Document> collection(SourceSpec spec) {
        return connections.database(spec.connection()).getCollection(spec.entity());
    }

    /** The paged reader. */
    private static final class MongoKeysetReader implements SourceCursorReader {

        private final MongoCollection<Document> collection;
        private final SourceSpec spec;
        private final ReadRequest request;
        private final Document base;
        private final Document sort;
        private Iterator<Document> page = List.<Document>of().iterator();
        private SourceCursor cursor;
        private boolean exhausted;

        MongoKeysetReader(MongoCollection<Document> collection, SourceSpec spec, ReadRequest request) {
            this.collection = collection;
            this.spec = spec;
            this.request = request;
            this.cursor = request.resumeAfter();
            this.base = MongoFilters.staticFilter(spec.where());
            this.sort = request.orderByUpdated() ? new Document(spec.updatedAt(), 1).append(spec.key(), 1)
                    : new Document(spec.key(), MongoConstants.PROJECTION_INCLUDE);
        }

        @Override
        public SourceRecord next() {
            if (!page.hasNext() && !exhausted) {
                loadPage();
            }
            if (!page.hasNext()) {
                return null;
            }
            Document doc = page.next();
            Object key = Values.path(doc, spec.key());
            Object updated = spec.updatedAt() == null ? null : Values.path(doc, spec.updatedAt());
            var updatedAt = updated == null ? null : Values.toInstant(updated, ZoneOffset.UTC);
            cursor = new SourceCursor(request.orderByUpdated() ? updatedAt : null, key);
            return new SourceRecord(key, updatedAt, doc);
        }

        private void loadPage() {
            Document filter = MongoFilters.page(base, spec.key(), spec.tenant(), spec.updatedAt(), request, cursor);
            List<Document> rows = new ArrayList<>(request.fetchSize());
            try {
                collection.find(filter).sort(sort).limit(request.fetchSize()).batchSize(request.fetchSize()).into(rows);
            } catch (MongoException e) {
                throw new SourceUnavailableException("MongoDB read failed on " + spec.entity() + ": " + e.getMessage(), e);
            }
            exhausted = rows.size() < request.fetchSize();
            page = rows.iterator();
        }

        @Override
        public void close() {
            page = List.<Document>of().iterator();
            exhausted = true;
        }
    }
}
