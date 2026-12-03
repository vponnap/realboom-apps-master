package com.railcab.reports.datasources.mysql.cursor;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

import lombok.extern.slf4j.Slf4j;

/**
 * Streams rows of a MySQL query as {@code Map<column, value>}. Owns the connection, statement and result set and MUST
 * be closed by the consumer, which is what releases the connection (it also closes itself once the rows run out).
 */
@Slf4j
public class MySqlResultCursor implements Iterator<Map<String, Object>>, AutoCloseable {

    private final Connection connection;
    private final Statement statement;
    private final ResultSet resultSet;
    private final String[] columns;

    private boolean advanced;
    private boolean hasRow;
    private boolean closed;

    public MySqlResultCursor(Connection connection, Statement statement, ResultSet resultSet) throws SQLException {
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
                throw new IllegalStateException("MySQL cursor read failed", ex);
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
            throw new IllegalStateException("MySQL cursor read failed", ex);
        }
        advanced = false;
        return row;
    }

    /** Maps JDBC date/time types to the Java time types the report writers already receive from other sources. */
    static Object normalize(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (value instanceof Time t) {
            return t.toLocalTime();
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
            log.debug("Ignoring failure while closing MySQL resource", ex);
        }
    }
}
