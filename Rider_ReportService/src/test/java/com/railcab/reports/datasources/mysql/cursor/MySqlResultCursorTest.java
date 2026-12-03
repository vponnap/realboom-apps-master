package com.railcab.reports.datasources.mysql.cursor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MySqlResultCursorTest {

    private Connection connection;
    private Statement statement;
    private ResultSet rs;
    private MySqlResultCursor cursor;

    @BeforeEach
    void setUp() throws Exception {
        connection = mock(Connection.class);
        statement = mock(Statement.class);
        rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(1);
        when(meta.getColumnLabel(1)).thenReturn("c");
        cursor = new MySqlResultCursor(connection, statement, rs);
    }

    @Test
    void normalisesDatesAndTimesAndPassesOtherValuesThrough() {
        assertThat(MySqlResultCursor.normalize(java.sql.Date.valueOf("2025-05-06"))).isEqualTo(LocalDate.of(2025, 5, 6));
        assertThat(MySqlResultCursor.normalize(Time.valueOf("07:08:09"))).isEqualTo(LocalTime.of(7, 8, 9));
        assertThat(MySqlResultCursor.normalize("x")).isEqualTo("x");
        assertThat(MySqlResultCursor.normalize(null)).isNull();
    }

    @Test
    void hasNextIsIdempotentAndNextConsumesTheRow() throws Exception {
        when(rs.next()).thenReturn(true, false);
        when(rs.getObject(1)).thenReturn("v");

        assertThat(cursor.hasNext()).isTrue();
        assertThat(cursor.hasNext()).isTrue();
        assertThat(cursor.next()).containsEntry("c", "v");
        assertThat(cursor.hasNext()).isFalse();
        assertThatThrownBy(cursor::next).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void exhaustionClosesEverythingOnce() throws Exception {
        when(rs.next()).thenReturn(false);

        assertThat(cursor.hasNext()).isFalse();
        cursor.close();

        verify(rs).close();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void aReadFailureClosesTheCursorAndSurfacesAsIllegalState() throws Exception {
        when(rs.next()).thenThrow(new SQLException("lost"));

        assertThatThrownBy(cursor::hasNext).isInstanceOf(IllegalStateException.class);
        verify(connection).close();

        assertThat(cursor.hasNext()).isFalse();
    }

    @Test
    void aColumnReadFailureClosesTheCursor() throws Exception {
        when(rs.next()).thenReturn(true);
        when(rs.getObject(1)).thenThrow(new SQLException("bad column"));

        assertThatThrownBy(cursor::next).isInstanceOf(IllegalStateException.class);
        verify(connection).close();
    }

    @Test
    void closeFailuresAreSwallowed() throws Exception {
        doThrow(new SQLException("x")).when(rs).close();
        doThrow(new SQLException("y")).when(statement).close();

        cursor.close();

        verify(connection).close();
    }
}
