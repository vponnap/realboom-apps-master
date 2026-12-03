package com.railcab.searchsync.adapter.out.mongo;

import java.util.Set;

/** Wire constants of the MongoDB source adapter: query operators, index metadata fields and the key envelope. */
final class MongoConstants {

    // Query operators.
    static final String OP_GT = "$gt";
    static final String OP_GTE = "$gte";
    static final String OP_LT = "$lt";
    static final String OP_NE = "$ne";
    static final String OP_IN = "$in";
    static final String OP_AND = "$and";
    static final String OP_OR = "$or";

    /** Operators that run server-side JavaScript or arbitrary expressions; refused in an operator-owned filter. */
    static final Set<String> FORBIDDEN_OPERATORS = Set.of("$where", "$function", "$accumulator", "$expr");

    /** Prefix of MongoDB's own collections, which a job may never read. */
    static final String SYSTEM_COLLECTION_PREFIX = "system.";

    // listIndexes() document fields.
    static final String INDEX_KEY = "key";
    static final String INDEX_HIDDEN = "hidden";
    static final String INDEX_PARTIAL_FILTER = "partialFilterExpression";

    /** Projection value that includes a field. */
    static final int PROJECTION_INCLUDE = 1;

    /** Field of the one-entry document an encoded source key is wrapped in ({"v": key}). */
    static final String KEY_ENVELOPE = "v";

    private MongoConstants() {
    }
}
