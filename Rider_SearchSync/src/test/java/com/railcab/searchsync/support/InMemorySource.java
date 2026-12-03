package com.railcab.searchsync.support;

import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.rules.Values;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCapability;
import com.railcab.searchsync.domain.source.SourceCursor;
import com.railcab.searchsync.domain.source.SourceCursorReader;
import com.railcab.searchsync.domain.source.SourceReaderFactory;
import com.railcab.searchsync.domain.source.SourceRecord;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** A source type "memory" over lists of rows, honouring keyset semantics, for application and batch tests. */
public class InMemorySource implements SourceReaderFactory {

    public final Map<String, List<Map<String, Object>>> tables = new TreeMap<>();
    public boolean indexPresent = true;
    public int opened;

    public void table(String name, List<Map<String, Object>> rows) {
        tables.put(name, new ArrayList<>(rows));
    }

    @Override
    public String type() {
        return "memory";
    }

    @Override
    public Set<SourceCapability> capabilities() {
        return Set.of(SourceCapability.KEY_LOOKUP, SourceCapability.INDEX_CHECK, SourceCapability.UPDATED_AT_READ);
    }

    @Override
    public SourceCursorReader open(SourceSpec spec, ReadRequest request) {
        opened++;
        List<Map<String, Object>> rows = new ArrayList<>(tables.getOrDefault(spec.entity(), List.of()));
        Comparator<Map<String, Object>> byKey = Comparator.comparing(r -> String.valueOf(r.get(spec.key())));
        if (request.orderByUpdated()) {
            rows.removeIf(r -> r.get(spec.updatedAt()) == null);
            rows.sort(Comparator.<Map<String, Object>, Instant>comparing(r -> (Instant) r.get(spec.updatedAt())).thenComparing(byKey));
        } else {
            rows.sort(byKey);
        }
        Iterator<Map<String, Object>> it = rows.stream()
                .filter(r -> request.tenant() == null || request.tenant().equals(r.get(spec.tenant())))
                .filter(r -> request.from() == null || !((Instant) r.get(spec.updatedAt())).isBefore(request.from()))
                .filter(r -> request.to() == null || ((Instant) r.get(spec.updatedAt())).isBefore(request.to()))
                .filter(r -> after(spec, request, r)).iterator();
        return new SourceCursorReader() {
            @Override
            public SourceRecord next() {
                if (!it.hasNext()) {
                    return null;
                }
                Map<String, Object> row = it.next();
                Object updated = spec.updatedAt() == null ? null : row.get(spec.updatedAt());
                return new SourceRecord(row.get(spec.key()), (Instant) updated, row);
            }

            @Override
            public void close() {
            }
        };
    }

    private static boolean after(SourceSpec spec, ReadRequest request, Map<String, Object> row) {
        SourceCursor cursor = request.resumeAfter();
        if (cursor == null) {
            return true;
        }
        String key = String.valueOf(row.get(spec.key()));
        String last = String.valueOf(cursor.key());
        if (request.orderByUpdated() && cursor.updatedAt() != null) {
            Instant updated = (Instant) row.get(spec.updatedAt());
            int c = updated.compareTo(cursor.updatedAt());
            return c > 0 || (c == 0 && key.compareTo(last) > 0);
        }
        return key.compareTo(last) > 0;
    }

    @Override
    public String encodeKey(Object key) {
        return String.valueOf(key);
    }

    @Override
    public Object decodeKey(String encoded) {
        return encoded;
    }

    @Override
    public Set<String> existingKeys(SourceSpec spec, Collection<String> keys) {
        Set<String> wanted = new HashSet<>(keys);
        Set<String> found = new HashSet<>();
        for (Map<String, Object> row : tables.getOrDefault(spec.entity(), List.of())) {
            String key = Values.keyText(row.get(spec.key()));
            if (wanted.contains(key)) {
                found.add(key);
            }
        }
        return found;
    }

    @Override
    public void verifyUpdatedAtIndex(SourceSpec spec) {
        if (!indexPresent) {
            throw new IllegalStateException("no index on " + spec.updatedAt());
        }
    }
}
