package com.railcab.searchsync.adapter.out.mongo;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCursor;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;
import org.bson.Document;

/**
 * Builds the MongoDB filters of a keyset read. The operator-owned {@code where} filter is parsed and checked for
 * server-side JavaScript; every dynamic value (tenant, range, cursor) is a typed value inside the filter document, never
 * concatenated into text.
 */
final class MongoFilters {

    private static final Pattern COLLECTION = Pattern.compile("^[A-Za-z0-9_][A-Za-z0-9_.\\-]*$");

    private MongoFilters() {
    }

    /** Checks a collection name: no operators, no system collections. */
    static String collection(String name, String what) {
        if (name == null || !COLLECTION.matcher(name).matches() || name.startsWith(MongoConstants.SYSTEM_COLLECTION_PREFIX)) {
            throw new InvalidJobException(what + " is not a plain collection name: '" + name + "'");
        }
        return name;
    }

    /** Parses the static filter; empty document when none. */
    static Document staticFilter(String where) {
        if (where == null || where.isBlank()) {
            return new Document();
        }
        Document parsed;
        try {
            parsed = Document.parse(where);
        } catch (RuntimeException e) {
            throw new InvalidJobException("source.where is not a valid JSON filter: " + e.getMessage());
        }
        rejectOperators(parsed);
        return parsed;
    }

    private static void rejectOperators(Object node) {
        if (node instanceof Document document) {
            for (var entry : document.entrySet()) {
                if (MongoConstants.FORBIDDEN_OPERATORS.contains(entry.getKey())) {
                    throw new InvalidJobException("source.where must not use " + entry.getKey());
                }
                rejectOperators(entry.getValue());
            }
        } else if (node instanceof List<?> list) {
            list.forEach(MongoFilters::rejectOperators);
        }
    }

    /** The full filter for one page: static filter, tenant, range and the keyset predicate after the cursor. */
    static Document page(Document base, String keyField, String tenantField, String updatedField, ReadRequest request,
                         SourceCursor after) {
        List<Document> clauses = new ArrayList<>();
        if (!base.isEmpty()) {
            clauses.add(base);
        }
        if (request.tenant() != null) {
            clauses.add(new Document(tenantField, request.tenant()));
        }
        if (request.orderByUpdated()) {
            Document range = new Document();
            if (request.from() != null) {
                range.append(MongoConstants.OP_GTE, Date.from(request.from()));
            }
            if (request.to() != null) {
                range.append(MongoConstants.OP_LT, Date.from(request.to()));
            }
            if (range.isEmpty()) {
                range.append(MongoConstants.OP_NE, null);
            }
            clauses.add(new Document(updatedField, range));
        }
        if (after != null) {
            clauses.add(request.orderByUpdated() && after.updatedAt() != null
                    ? after(keyField, updatedField, after.updatedAt(), after.key())
                    : new Document(keyField, new Document(MongoConstants.OP_GT, after.key())));
        }
        return clauses.isEmpty() ? new Document() : clauses.size() == 1 ? clauses.get(0) : new Document(MongoConstants.OP_AND, clauses);
    }

    private static Document after(String keyField, String updatedField, Instant updatedAt, Object key) {
        Date date = Date.from(updatedAt);
        return new Document(MongoConstants.OP_OR, List.of(
                new Document(updatedField, new Document(MongoConstants.OP_GT, date)),
                new Document(updatedField, date).append(keyField, new Document(MongoConstants.OP_GT, key))));
    }
}
