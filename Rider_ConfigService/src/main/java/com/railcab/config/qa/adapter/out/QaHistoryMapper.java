package com.railcab.config.qa.adapter.out;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.railcab.config.qa.domain.QaTestCaseResult;

/** Converts a test case's history to and from the plain JSON maps both adapters store. */
public final class QaHistoryMapper {

    private QaHistoryMapper() {
    }

    /** The history as storable maps (times as ISO-8601 text). */
    public static List<Map<String, Object>> toMaps(List<QaTestCaseResult> history) {
        return history.stream().map(h -> {
            Map<String, Object> m = new HashMap<>();
            m.put(QaPersistenceConstants.HISTORY_RUN_ID, h.runId());
            m.put(QaPersistenceConstants.HISTORY_RELEASE, h.release());
            m.put(QaPersistenceConstants.HISTORY_STARTED_AT, h.startedAt().toString());
            m.put(QaPersistenceConstants.HISTORY_STATUS, h.status());
            m.put(QaPersistenceConstants.HISTORY_DURATION_MS, h.durationMs());
            m.put(QaPersistenceConstants.HISTORY_FAILURE_MESSAGE, h.failureMessage());
            m.put(QaPersistenceConstants.HISTORY_REPORT_URL, h.reportUrl());
            m.put(QaPersistenceConstants.HISTORY_EVIDENCE, QaEvidenceMapper.toMaps(h.evidence()));
            return m;
        }).toList();
    }

    /** The history from stored maps; a null list gives an empty one. */
    public static List<QaTestCaseResult> fromMaps(List<Map<String, Object>> maps) {
        if (maps == null) {
            return List.of();
        }
        return maps.stream().map(m -> {
            Object duration = m.get(QaPersistenceConstants.HISTORY_DURATION_MS);
            return new QaTestCaseResult((String) m.get(QaPersistenceConstants.HISTORY_RUN_ID),
                    (String) m.get(QaPersistenceConstants.HISTORY_RELEASE),
                    Instant.parse((String) m.get(QaPersistenceConstants.HISTORY_STARTED_AT)),
                    (String) m.get(QaPersistenceConstants.HISTORY_STATUS),
                    duration instanceof Number n ? n.longValue() : 0L,
                    (String) m.get(QaPersistenceConstants.HISTORY_FAILURE_MESSAGE),
                    (String) m.get(QaPersistenceConstants.HISTORY_REPORT_URL),
                    QaEvidenceMapper.fromStored(m.get(QaPersistenceConstants.HISTORY_EVIDENCE)));
        }).toList();
    }
}
