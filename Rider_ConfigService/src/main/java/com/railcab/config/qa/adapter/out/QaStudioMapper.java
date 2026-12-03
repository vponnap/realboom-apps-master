package com.railcab.config.qa.adapter.out;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.railcab.config.qa.domain.QaStudioAssertion;

/** Converts the assertions of a studio case to and from the plain JSON maps both adapters store. */
public final class QaStudioMapper {

    private QaStudioMapper() {
    }

    /** The assertions as storable maps. */
    public static List<Map<String, Object>> toMaps(List<QaStudioAssertion> assertions) {
        return assertions.stream().map(a -> {
            Map<String, Object> m = new HashMap<>();
            m.put(QaPersistenceConstants.ASSERTION_TYPE, a.type());
            m.put(QaPersistenceConstants.ASSERTION_PATH, a.path());
            m.put(QaPersistenceConstants.ASSERTION_NAME, a.name());
            m.put(QaPersistenceConstants.ASSERTION_EXPECTED, a.expected());
            return m;
        }).toList();
    }

    /** The assertions from stored maps; a null list gives an empty one. */
    public static List<QaStudioAssertion> fromMaps(List<Map<String, Object>> maps) {
        if (maps == null) {
            return List.of();
        }
        return maps.stream().map(m -> new QaStudioAssertion((String) m.get(QaPersistenceConstants.ASSERTION_TYPE),
                (String) m.get(QaPersistenceConstants.ASSERTION_PATH), (String) m.get(QaPersistenceConstants.ASSERTION_NAME),
                m.get(QaPersistenceConstants.ASSERTION_EXPECTED))).toList();
    }

    /** A copy that keeps the order of the entries (the maps come back from JSON in stored order). */
    public static Map<String, String> pairs(Map<String, String> stored) {
        return stored == null ? new LinkedHashMap<>() : new LinkedHashMap<>(stored);
    }
}
