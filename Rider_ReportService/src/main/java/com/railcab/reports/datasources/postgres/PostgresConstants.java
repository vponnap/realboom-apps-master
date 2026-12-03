package com.railcab.reports.datasources.postgres;

/**
 * Fixed values for the PostgreSQL report data source. Environment-specific values (URLs, credentials) come from the
 * system configuration, never from here.
 */
public final class PostgresConstants {

    private PostgresConstants() {
    }

    /** Only PostgreSQL JDBC URLs are accepted, so a config cannot point the service at another driver. */
    public static final String JDBC_URL_PREFIX = "jdbc:postgresql:";
    public static final String DEFAULT_SCHEMA = "public";

    public static final int FETCH_SIZE = 5_000;
    public static final int MAX_ROWS = 100_000;
    public static final long MAX_ALLOWED_ROWS = 50_000L;
    public static final int CONNECT_TIMEOUT_SECONDS = 10;
    public static final int LOGIN_TIMEOUT_SECONDS = 10;
    public static final int SOCKET_TIMEOUT_SECONDS = 300;
    public static final int QUERY_TIMEOUT_SECONDS = 300;
    public static final String APPLICATION_NAME = "railcab-reports";
    public static final String SSL_MODE_REQUIRE = "require";

    public static final String PROP_USER = "user";
    public static final String PROP_PASSWORD = "password";
    public static final String PROP_SSL_MODE = "sslmode";
    public static final String PROP_APPLICATION_NAME = "ApplicationName";
    public static final String PROP_CONNECT_TIMEOUT = "connectTimeout";
    public static final String PROP_SOCKET_TIMEOUT = "socketTimeout";

    public static final String CORRELATION_PREFIX = "POSTGRES-";
    public static final String COUNT_ALIAS = "cnt";
    public static final String KEY_FOUND = "found";
    public static final String KEY_ALLOWED = "allowed";
    public static final String KEY_REASON = "reason";
    public static final String MERCHANT_COLUMN = "MID";

    public static final String SQL_TEST = "SELECT 1";
    public static final String SQL_LIST_TABLES = "SELECT table_name FROM information_schema.tables "
            + "WHERE table_schema = ? AND table_type IN ('BASE TABLE', 'VIEW') ORDER BY table_name";
    public static final String SQL_LIST_COLUMNS = "SELECT column_name FROM information_schema.columns "
            + "WHERE table_schema = ? AND table_name = ? ORDER BY ordinal_position";

    public static final String MSG_CONNECTION_OK = "PostgreSQL connection successful";
    public static final String MSG_CONNECTION_FAILED = "PostgreSQL connection failed: ";
    public static final String MSG_TABLES_OK = "Tables fetched successfully from PostgreSQL";
    public static final String MSG_COLUMNS_OK = "Columns fetched successfully from PostgreSQL";
    public static final String MSG_FETCH_FAILED = "Failed to fetch metadata from PostgreSQL: ";
    public static final String MSG_COUNT_OK = "Count retrieval successful";
    public static final String MSG_COUNT_VALIDATION_OK = "Count validation successful";
    public static final String MSG_ROW_LIMIT_EXCEEDED = "Row count exceeded the allowed limit";
    public static final String MSG_CURSOR_FETCHED = "Cursor fetched";
    public static final String MSG_OPERATION_NOT_SUPPORTED = "Operation not supported for PostgreSQL";
    public static final String MSG_MERCHANT_REQUIRED = "Merchant-specific PostgreSQL report requires merchantId";
    public static final String MSG_URL_REQUIRED = "PostgreSQL JDBC URL is mandatory";
    public static final String MSG_URL_INVALID = "PostgreSQL JDBC URL must start with " + JDBC_URL_PREFIX;
    public static final String MSG_USER_PASS_REQUIRED = "PostgreSQL username & password are mandatory";
    public static final String MSG_COLUMNS_REQUIRED = "PostgreSQL report requires at least one column";
    public static final String MSG_TABLE_REQUIRED = "PostgreSQL report requires a source table";
    public static final String ERR_CURSOR_FETCH_PREFIX = "Failed to fetch PostgreSQL cursor for table: ";
}
