package com.railcab.reports.util.report;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.reports.datasources.postgres.cursor.PostgresResultCursor;

class UnifiedDataIteratorCloseTest {

    @Test
    void closingReleasesAGenericSingleCursor() {
        PostgresResultCursor cursor = mock(PostgresResultCursor.class);

        UnifiedDataIterator.single((Iterator<Map<String, Object>>) cursor).close();

        verify(cursor).close();
    }

    @Test
    void closingReleasesEveryGenericMultiCursor() {
        PostgresResultCursor a = mock(PostgresResultCursor.class);
        PostgresResultCursor b = mock(PostgresResultCursor.class);
        Map<String, Iterator<Map<String, Object>>> map = new LinkedHashMap<>();
        map.put("a", a);
        map.put("b", b);

        UnifiedDataIterator.multiIterators(map).close();

        verify(a).close();
        verify(b).close();
    }

    @Test
    void plainIteratorsAreLeftAlone() {
        Iterator<Map<String, Object>> plain = List.<Map<String, Object>>of().iterator();

        assertThatCode(() -> UnifiedDataIterator.single(plain).close()).doesNotThrowAnyException();
    }

    @Test
    void aFailingCloseDoesNotPropagate() throws Exception {
        AutoClosingIterator failing = mock(AutoClosingIterator.class);
        doThrow(new IllegalStateException("boom")).when(failing).close();

        assertThatCode(() -> UnifiedDataIterator.single(failing).close()).doesNotThrowAnyException();
    }

    interface AutoClosingIterator extends Iterator<Map<String, Object>>, AutoCloseable {
    }
}
