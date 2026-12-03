package com.railcab.searchsync.application.mapping;

import com.railcab.searchsync.domain.document.SearchSlots;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.rules.Values;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns one source row into the slot-keyed map a service would publish: each mapping's value, then the owner key from the
 * job's tenant field, with null values removed (the services do {@code fields.values().removeIf(Objects::isNull)}).
 */
public final class FieldMapper {

    private final TransformEngine transforms;

    public FieldMapper(TransformEngine transforms) {
        this.transforms = transforms;
    }

    /** The payload for a row. */
    public Map<String, Object> payload(JobSpec job, Map<String, Object> row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (job.ownership().carriesOwnerKey()) {
            String owner = Values.asText(Values.path(row, job.source().tenant()));
            if (owner != null && !owner.isBlank()) {
                payload.put(SearchSlots.OWNER_KEY, owner);
            }
        }
        for (FieldMapping mapping : job.fields()) {
            List<Object> inputs = new ArrayList<>(mapping.from().size());
            for (String from : mapping.from()) {
                inputs.add(Values.path(row, from));
            }
            Object value = transforms.apply(mapping, inputs);
            if (value != null) {
                payload.put(mapping.to(), value);
            }
        }
        return payload;
    }

    /** The slots a job's mappings set (plus the owner key when the job carries one): what a MERGE clears or sets. */
    public static List<String> mappedSlots(JobSpec job) {
        List<String> slots = new ArrayList<>();
        if (job.ownership().carriesOwnerKey()) {
            slots.add(SearchSlots.OWNER_KEY);
        }
        for (FieldMapping mapping : job.fields()) {
            slots.add(mapping.to());
        }
        return slots;
    }
}
