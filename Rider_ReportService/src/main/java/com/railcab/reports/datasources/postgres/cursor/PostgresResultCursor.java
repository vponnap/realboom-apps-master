package com.railcab.reports.datasources.postgres.cursor;

import java.sql.Array;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import lombok.extern.slf4j.Slf4j;

/**
 * Streams rows of a PostgreSQL query as {@code Map<column, value>}. Owns the connection, statement and result set and
 * MUST be closed by the consumer, which is what releases the connection.
 */
@Slf4j
public class PostgresResultCursor implements Iterator<Map<String, Object>>, AutoCloseable {

    private final Connection connection;
    private final Statement statement;
    private final ResultSet resultSet;
    private final String[] columns;

    private boolean advanced;
    private boolean hasRow;
    private boolean closed;

    public PostgresResultCursor(Connection connection, Statement statement, ResultSet resultSet) throws SQLException {
        this.connection = connection;
        this.statement = statement;
        this.resultSet = resultSet;
        ResultSetMetaData meta = resultSet.getMetaData();
        this.columns = new String[meta.getColumnCount()];
        for (int i = 0; i < columns.length; i++) {
            columns[i] = meta.getColumnLabel(i + 1);
        }
    }

    @Override
    public boolean hasNext() {
        if (closed) {
            return false;
        }
        if (!advanced) {
            try {
                hasRow = resultSet.next();
            } catch (SQLException ex) {
                close();
                throw new IllegalStateException("PostgreSQL cursor read failed", ex);
            }
            advanced = true;
            if (!hasRow) {
                close();
            }
        }
        return hasRow;
    }

    @Override
    public Map<String, Object> next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        Map<String, Object> row = new LinkedHashMap<>();
        try {
            for (int i = 0; i < columns.length; i++) {
                row.put(columns[i], normalize(resultSet.getObject(i + 1)));
            }
        } catch (SQLException ex) {
            close();
            throw new IllegalStateException("PostgreSQL cursor read failed", ex);
        }
        advanced = false;
        return row;
    }

    /**
     * Maps JDBC types to the Java time/text types the report writers already receive from the other sources.
     */
    static Object normalize(Object value) throws SQLException {
        if (value == null) {
            return null;
        }
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (value instanceof Time t) {
            return t.toLocalTime();
        }
        if (value instanceof Array array) {
            Object[] items = (Object[]) array.getArray();
            List<Object> list = new ArrayList<>(items.length);
            for (Object item : items) {
                list.add(normalize(item));
            }
            return list;
        }
        if (value instanceof org.postgresql.util.PGobject pg) {
            return pg.getValue();
        }
        return value;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        closeQuietly(resultSet);
        closeQuietly(statement);
        closeQuietly(connection);
    }

    private void closeQuietly(AutoCloseable resource) {
        try {
            resource.close();
        } catch (Exception ex) {
            log.debug("Ignoring failure while closing PostgreSQL resource", ex);
        }
    }
}
