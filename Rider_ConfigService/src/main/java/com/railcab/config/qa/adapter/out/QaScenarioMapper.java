package com.railcab.config.qa.adapter.out;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.railcab.config.qa.domain.QaScenario;

/** Converts scenarios to and from the plain JSON maps both adapters store. */
public final class QaScenarioMapper {

    private QaScenarioMapper() {
    }

    /** Scenarios as storable maps. */
    public static List<Map<String, Object>> toMaps(List<QaScenario> scenarios) {
        return scenarios.stream().map(QaScenarioMapper::toMap).toList();
    }

    /** Scenarios from stored maps; a null list gives an empty one. Fields stored before the dashboard are null. */
    public static List<QaScenario> fromMaps(List<Map<String, Object>> maps) {
        return maps == null ? List.of() : maps.stream().map(QaScenarioMapper::fromMap).toList();
    }

    private static Map<String, Object> toMap(QaScenario s) {
        Map<String, Object> m = new HashMap<>();
        m.put(QaPersistenceConstants.SCENARIO_FEATURE, s.feature());
        m.put(QaPersistenceConstants.SCENARIO_NAME, s.name());
        m.put(QaPersistenceConstants.SCENARIO_TAGS, s.tags());
        m.put(QaPersistenceConstants.SCENARIO_PILOT_ID, s.pilotId());
        m.put(QaPersistenceConstants.SCENARIO_STATUS, s.status());
        m.put(QaPersistenceConstants.SCENARIO_DURATION_MS, s.durationMs());
        m.put(QaPersistenceConstants.SCENARIO_FAILURE_MESSAGE, s.failureMessage());
        m.put(QaPersistenceConstants.SCENARIO_TC_ID, s.tcId());
        m.put(QaPersistenceConstants.SCENARIO_TEST_KEY, s.testKey());
        m.put(QaPersistenceConstants.SCENARIO_APP, s.app());
        m.put(QaPersistenceConstants.SCENARIO_MODULE, s.module());
        m.put(QaPersistenceConstants.SCENARIO_SUB_MODULE, s.subModule());
        m.put(QaPersistenceConstants.SCENARIO_EVIDENCE, QaEvidenceMapper.toMaps(s.evidence()));
        return m;
    }

    private static QaScenario fromMap(Map<String, Object> m) {
        Object tags = m.get(QaPersistenceConstants.SCENARIO_TAGS);
        List<String> tagList = tags instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of();
        Object duration = m.get(QaPersistenceConstants.SCENARIO_DURATION_MS);
        return new QaScenario((String) m.get(QaPersistenceConstants.SCENARIO_FEATURE),
                (String) m.get(QaPersistenceConstants.SCENARIO_NAME), tagList,
                (String) m.get(QaPersistenceConstants.SCENARIO_PILOT_ID),
                (String) m.get(QaPersistenceConstants.SCENARIO_STATUS),
                duration instanceof Number n ? n.longValue() : 0L,
                (String) m.get(QaPersistenceConstants.SCENARIO_FAILURE_MESSAGE),
                (String) m.get(QaPersistenceConstants.SCENARIO_TC_ID),
                (String) m.get(QaPersistenceConstants.SCENARIO_TEST_KEY),
                (String) m.get(QaPersistenceConstants.SCENARIO_APP),
                (String) m.get(QaPersistenceConstants.SCENARIO_MODULE),
                (String) m.get(QaPersistenceConstants.SCENARIO_SUB_MODULE),
                QaEvidenceMapper.fromStored(m.get(QaPersistenceConstants.SCENARIO_EVIDENCE)));
    }
}
