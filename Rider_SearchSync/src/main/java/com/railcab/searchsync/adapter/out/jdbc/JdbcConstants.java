package com.railcab.searchsync.adapter.out.jdbc;

/** Fixed values of the JDBC source adapter: pool defaults, connection option names, key tags and SQL metadata names. */
final class JdbcConstants {

    // Connection pool.
    static final int DEFAULT_POOL_SIZE = 2;
    static final long CONNECTION_TIMEOUT_MS = 10_000;
    static final int MIN_IDLE = 0;
    static final String POOL_NAME_PREFIX = "searchsync-";

    // Connection option names (ConnectionSpec#options()).
    static final String OPTION_POOL_SIZE = "pool-size";
    static final String OPTION_DRIVER = "driver-class-name";

    // Type tags of an encoded source key ("L:42"); TAG_LENGTH is the length of every tag.
    static final String TAG_LONG = "L:";
    static final String TAG_DECIMAL = "N:";
    static final String TAG_UUID = "U:";
    static final String TAG_STRING = "S:";
    static final int TAG_LENGTH = 2;

    // DatabaseMetaData#getIndexInfo columns and type names.
    static final String META_COLUMN_NAME = "COLUMN_NAME";
    static final String META_ORDINAL_POSITION = "ORDINAL_POSITION";
    static final short FIRST_INDEX_POSITION = 1;
    static final String TYPE_NAME_UUID = "uuid";
    static final String SCHEMA_SEPARATOR_REGEX = "\\.";

    /** Alias of a custom query wrapped as a subquery. */
    static final String SUBQUERY_ALIAS = "q";

    private JdbcConstants() {
    }
}
