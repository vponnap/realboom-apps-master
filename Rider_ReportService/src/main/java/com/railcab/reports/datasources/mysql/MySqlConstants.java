package com.railcab.reports.datasources.mysql;

/**
 * Fixed values for the MySQL report data source. Environment-specific values (URLs, credentials) come from the system
 * configuration, never from here.
 */
public final class MySqlConstants {

    private MySqlConstants() {
    }

    /** Only MySQL JDBC URLs are accepted, so a config cannot point the service at another driver. */
    public static final String JDBC_URL_PREFIX = "jdbc:mysql:";

    public static final int FETCH_SIZE = 5_000;
    public static final int MAX_ROWS = 100_000;
    public static final long MAX_ALLOWED_ROWS = 50_000L;
    public static final int CONNECT_TIMEOUT_MS = 10_000;
    public static final int SOCKET_TIMEOUT_MS = 300_000;
    public static final int QUERY_TIMEOUT_SECONDS = 300;

    public static final String PROP_USER = "user";
    public static final String PROP_PASSWORD = "password";
    public static final String PROP_SSL_MODE = "sslMode";
    public static final String SSL_MODE_REQUIRED = "REQUIRED";
    public static final String PROP_CONNECT_TIMEOUT = "connectTimeout";
    public static final String PROP_SOCKET_TIMEOUT = "socketTimeout";
    /** Server-side cursor, so a large report streams in batches instead of being buffered in memory. */
    public static final String PROP_USE_CURSOR_FETCH = "useCursorFetch";
    public static final String PROP_ZERO_DATE = "zeroDateTimeBehavior";
    public static final String ZERO_DATE_TO_NULL = "CONVERT_TO_NULL";
    public static final String PROP_LOCAL_INFILE = "allowLoadLocalInfile";
    public static final String PROP_MULTI_QUERIES = "allowMultiQueries";
    public static final String TRUE = "true";
    public static final String FALSE = "false";

    public static final String CORRELATION_PREFIX = "MYSQL-";
    public static final String COUNT_ALIAS = "cnt";
    public static final String KEY_FOUND = "found";
    public static final String KEY_ALLOWED = "allowed";
    public static final String KEY_REASON = "reason";
    public static final String MERCHANT_COLUMN = "MID";

    public static final String SQL_TEST = "SELECT 1";
    /** {@code table_schema} falls back to the connection's current database when the config names none. */
    public static final String SQL_LIST_TABLES = "SELECT table_name FROM information_schema.tables "
            + "WHERE table_schema = COALESCE(?, DATABASE()) AND table_type IN ('BASE TABLE', 'VIEW') "
            + "ORDER BY table_name";
    public static final String SQL_LIST_COLUMNS = "SELECT column_name FROM information_schema.columns "
            + "WHERE table_schema = COALESCE(?, DATABASE()) AND table_name = ? ORDER BY ordinal_position";

    public static final String MSG_CONNECTION_OK = "MySQL connection successful";
    public static final String MSG_CONNECTION_FAILED = "MySQL connection failed: ";
    public static final String MSG_TABLES_OK = "Tables fetched successfully from MySQL";
    public static final String MSG_COLUMNS_OK = "Columns fetched successfully from MySQL";
    public static final String MSG_FETCH_FAILED = "Failed to fetch metadata from MySQL: ";
    public static final String MSG_COUNT_OK = "Count retrieval successful";
    public static final String MSG_COUNT_VALIDATION_OK = "Count validation successful";
    public static final String MSG_ROW_LIMIT_EXCEEDED = "Row count exceeded the allowed limit";
    public static final String MSG_CURSOR_FETCHED = "Cursor fetched";
    public static final String MSG_MERCHANT_REQUIRED = "Merchant-specific MySQL report requires merchantId";
    public static final String MSG_URL_REQUIRED = "MySQL JDBC URL is mandatory";
    public static final String MSG_URL_INVALID = "MySQL JDBC URL must start with " + JDBC_URL_PREFIX;
    public static final String MSG_USER_PASS_REQUIRED = "MySQL username & password are mandatory";
    public static final String MSG_TABLE_REQUIRED = "MySQL report requires a source table";
    public static final String ERR_CURSOR_FETCH_PREFIX = "Failed to fetch MySQL cursor for table: ";
}
