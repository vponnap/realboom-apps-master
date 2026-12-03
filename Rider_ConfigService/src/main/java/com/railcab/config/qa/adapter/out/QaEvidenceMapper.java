package com.railcab.config.qa.adapter.out;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.railcab.config.qa.domain.QaEvidence;

/** Converts the evidence of a scenario or of a test case result to and from the plain JSON maps both adapters store. */
public final class QaEvidenceMapper {

    private QaEvidenceMapper() {
    }

    /** The evidence as storable maps. */
    public static List<Map<String, Object>> toMaps(List<QaEvidence> evidence) {
        return evidence.stream().map(e -> {
            Map<String, Object> m = new HashMap<>();
            m.put(QaPersistenceConstants.EVIDENCE_DOCUMENT_ID, e.documentId());
            m.put(QaPersistenceConstants.EVIDENCE_KIND, e.kind());
            m.put(QaPersistenceConstants.EVIDENCE_NAME, e.name());
            return m;
        }).toList();
    }

    /** The evidence from a stored value; anything that is not a list of maps (including nothing stored) gives an empty list. */
    public static List<QaEvidence> fromStored(Object stored) {
        if (!(stored instanceof List<?> list)) {
            return List.of();
        }
        return list.stream().filter(Map.class::isInstance).map(item -> (Map<?, ?>) item)
                .map(m -> new QaEvidence((String) m.get(QaPersistenceConstants.EVIDENCE_DOCUMENT_ID),
                        (String) m.get(QaPersistenceConstants.EVIDENCE_KIND), (String) m.get(QaPersistenceConstants.EVIDENCE_NAME)))
                .toList();
    }
}
