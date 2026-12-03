package com.railcab.searchsync.adapter.out.jdbc;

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
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * JDBC source (PostgreSQL, MySQL, and any other database with a driver on the class path). Reads with keyset pagination
 * ({@link KeysetSql}) over read-only connections, one bounded page per statement, binding every dynamic value.
 */
public final class JdbcSourceReaderFactory implements SourceReaderFactory {

    /** The {@code source.type} served by this factory. */
    public static final String TYPE = "jdbc";


    private final JdbcConnections connections;

    public JdbcSourceReaderFactory(JdbcConnections connections) {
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
            Identifiers.selectStatement(spec.query(), SyncConstants.FIELD_SOURCE_QUERY);
            if (spec.hasArchive()) {
                throw new InvalidJobException("an archive source needs a table entity, not a query");
            }
        } else {
            Identifiers.sqlIdentifier(spec.entity(), SyncConstants.FIELD_SOURCE_ENTITY);
        }
        if (spec.hasArchive()) {
            Identifiers.sqlIdentifier(spec.archiveEntity(), SyncConstants.FIELD_SOURCE_ARCHIVE_ENTITY);
        }
        spec.columns().forEach(column -> Identifiers.sqlColumn(column, SyncConstants.FIELD_SOURCE_COLUMNS));
        Identifiers.sqlColumn(spec.key(), SyncConstants.FIELD_SOURCE_KEY);
        if (spec.tenant() != null) {
            Identifiers.sqlColumn(spec.tenant(), SyncConstants.FIELD_SOURCE_TENANT);
        }
        if (spec.updatedAt() != null) {
            Identifiers.sqlColumn(spec.updatedAt(), SyncConstants.FIELD_SOURCE_UPDATED_AT);
        }
        if (spec.where() != null && !spec.where().isBlank()) {
            Identifiers.whereFragment(spec.where(), SyncConstants.FIELD_SOURCE_WHERE);
        }
    }

    @Override
    public SourceCursorReader open(SourceSpec spec, ReadRequest request) {
        return new JdbcKeysetReader(connections.dataSource(spec.connection()), connections.zone(spec.connection()), spec, request);
    }

    @Override
    public String encodeKey(Object key) {
        if (key instanceof Long || key instanceof Integer || key instanceof Short) {
            return JdbcConstants.TAG_LONG + key;
        }
        if (key instanceof BigDecimal decimal) {
            return JdbcConstants.TAG_DECIMAL + decimal.toPlainString();
        }
        if (key instanceof UUID uuid) {
            return JdbcConstants.TAG_UUID + uuid;
        }
        return JdbcConstants.TAG_STRING + key;
    }

    @Override
    public Object decodeKey(String encoded) {
        String value = encoded.substring(JdbcConstants.TAG_LENGTH);
        if (encoded.startsWith(JdbcConstants.TAG_LONG)) {
            return Long.parseLong(value);
        }
        if (encoded.startsWith(JdbcConstants.TAG_DECIMAL)) {
            return new BigDecimal(value);
        }
        if (encoded.startsWith(JdbcConstants.TAG_UUID)) {
            return UUID.fromString(value);
        }
        return value;
    }

    @Override
    public Set<String> existingKeys(SourceSpec spec, Collection<String> keys) {
        if (keys.isEmpty()) {
            return Set.of();
        }
        DataSource dataSource = connections.dataSource(spec.connection());
        try (Connection connection = dataSource.getConnection()) {
            int type = keyType(connection, spec);
            String typeName = keyTypeName(connection, spec);
            List<Object> bound = new ArrayList<>();
            for (String key : keys) {
                bound.add(convertKey(key, type, typeName));
            }
            KeysetSql.Statement statement = KeysetSql.lookup(spec, bound);
            Set<String> found = new HashSet<>();
            try (PreparedStatement ps = connection.prepareStatement(statement.sql())) {
                bind(ps, statement.parameters(), calendar(connections.zone(spec.connection())));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        found.add(Values.keyText(rs.getObject(1)));
                    }
                }
            }
            return found;
        } catch (SQLException e) {
            throw new SourceUnavailableException("key lookup failed on " + describe(spec) + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void verifyUpdatedAtIndex(SourceSpec spec) {
        if (spec.usesQuery()) {
            throw new InvalidJobException("a custom query cannot be checked for a supporting index; verify it yourself and set source.index-check: SKIP");
        }
        try (Connection connection = connections.dataSource(spec.connection()).getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            String[] parts = spec.entity().split("\\.");
            String table = parts[parts.length - 1];
            String schema = parts.length > 1 ? parts[0] : null;
            for (String candidate : new String[] {table, table.toLowerCase(Locale.ROOT), table.toUpperCase(Locale.ROOT)}) {
                try (ResultSet rs = meta.getIndexInfo(null, schema, candidate, false, true)) {
                    while (rs.next()) {
                        String column = rs.getString(JdbcConstants.META_COLUMN_NAME);
                        if (column != null && column.equalsIgnoreCase(spec.updatedAt()) && rs.getShort(JdbcConstants.META_ORDINAL_POSITION) == JdbcConstants.FIRST_INDEX_POSITION) {
                            return;
                        }
                    }
                }
            }
        } catch (SQLException e) {
            throw new SourceUnavailableException("cannot read the indexes of " + spec.entity() + ": " + e.getMessage(), e);
        }
        throw new IllegalStateException("table " + spec.entity() + " has no index starting with " + spec.updatedAt()
                + "; create one on (" + spec.updatedAt() + ", " + spec.key() + ") before running by updated-at (or set source.index-check: SKIP)");
    }

    private static int keyType(Connection connection, SourceSpec spec) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(KeysetSql.probe(spec))) {
            return ps.getMetaData().getColumnType(1);
        }
    }

    private static String keyTypeName(Connection connection, SourceSpec spec) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(KeysetSql.probe(spec))) {
            return ps.getMetaData().getColumnTypeName(1);
        }
    }

    private static Object convertKey(String key, int sqlType, String typeName) {
        switch (sqlType) {
            case Types.BIGINT, Types.INTEGER, Types.SMALLINT, Types.TINYINT:
                return Long.parseLong(key);
            case Types.NUMERIC, Types.DECIMAL:
                return new BigDecimal(key);
            default:
                return typeName != null && typeName.equalsIgnoreCase(JdbcConstants.TYPE_NAME_UUID) ? UUID.fromString(key) : key;
        }
    }

    private static String describe(SourceSpec spec) {
        return spec.usesQuery() ? "a custom query" : spec.entity();
    }

    static Calendar calendar(ZoneId zone) {
        return Calendar.getInstance(TimeZone.getTimeZone(zone));
    }

    static void bind(PreparedStatement ps, List<Object> parameters, Calendar calendar) throws SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            Object value = parameters.get(i);
            if (value instanceof Instant instant) {
                ps.setTimestamp(i + 1, Timestamp.from(instant), calendar);
            } else {
                ps.setObject(i + 1, value);
            }
        }
    }

    /** The paged reader: one bounded statement per page, a fresh read-only connection each time. */
    private static final class JdbcKeysetReader implements SourceCursorReader {

        private final DataSource dataSource;
        private final ZoneId zone;
        private final SourceSpec spec;
        private final ReadRequest request;
        private Iterator<SourceRecord> page = List.<SourceRecord>of().iterator();
        private SourceCursor cursor;
        private boolean exhausted;

        JdbcKeysetReader(DataSource dataSource, ZoneId zone, SourceSpec spec, ReadRequest request) {
            this.dataSource = dataSource;
            this.zone = zone;
            this.spec = spec;
            this.request = request;
            this.cursor = request.resumeAfter();
        }

        @Override
        public SourceRecord next() {
            if (!page.hasNext() && !exhausted) {
                loadPage();
            }
            if (!page.hasNext()) {
                return null;
            }
            SourceRecord record = page.next();
            cursor = new SourceCursor(request.orderByUpdated() ? record.updatedAt() : null, record.key());
            return record;
        }

        private void loadPage() {
            KeysetSql.Statement statement = KeysetSql.page(spec, request, cursor);
            List<SourceRecord> rows = new ArrayList<>(request.fetchSize());
            Calendar calendar = calendar(zone);
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement ps = connection.prepareStatement(statement.sql())) {
                ps.setFetchSize(request.fetchSize());
                ps.setMaxRows(request.fetchSize());
                bind(ps, statement.parameters(), calendar);
                try (ResultSet rs = ps.executeQuery()) {
                    ResultSetMetaData meta = rs.getMetaData();
                    while (rs.next()) {
                        rows.add(toRecord(rs, meta, calendar));
                    }
                }
            } catch (SQLException e) {
                throw new SourceUnavailableException("JDBC read failed on " + describe(spec) + ": " + e.getMessage(), e);
            }
            exhausted = rows.size() < request.fetchSize();
            page = rows.iterator();
        }

        private SourceRecord toRecord(ResultSet rs, ResultSetMetaData meta, Calendar calendar) throws SQLException {
            Map<String, Object> values = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                values.put(meta.getColumnLabel(i), value(rs, meta, i, calendar));
            }
            Object key = values.get(spec.key());
            Object updated = spec.updatedAt() == null ? null : values.get(spec.updatedAt());
            Instant updatedAt = updated == null ? null : Values.toInstant(updated, zone);
            return new SourceRecord(key, updatedAt, values);
        }

        private static Object value(ResultSet rs, ResultSetMetaData meta, int column, Calendar calendar) throws SQLException {
            switch (meta.getColumnType(column)) {
                case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE:
                    Timestamp timestamp = rs.getTimestamp(column, calendar);
                    return timestamp == null ? null : timestamp.toInstant();
                case Types.DATE:
                    java.sql.Date date = rs.getDate(column, calendar);
                    return date == null ? null
                            : Instant.ofEpochMilli(date.getTime()).atZone(calendar.getTimeZone().toZoneId()).toLocalDate();
                case Types.CLOB, Types.NCLOB:
                    return rs.getString(column);
                case Types.ARRAY:
                    java.sql.Array array = rs.getArray(column);
                    return array == null ? null : List.of((Object[]) array.getArray());
                default:
                    return rs.getObject(column);
            }
        }

        @Override
        public void close() {
            page = List.<SourceRecord>of().iterator();
            exhausted = true;
        }
    }
}
