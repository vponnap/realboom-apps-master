package com.railcab.searchsync.domain.job;

import com.railcab.searchsync.domain.error.InvalidJobException;
import java.util.List;
import java.util.Locale;

/**
 * A complete, config-declared sync job for one SearchAPI model. Adding an entity is adding one of these.
 *
 * @param name      the job's name (argument {@code --job})
 * @param model     the Rider_SearchAPI {@code SearchModel} code
 * @param ownership how the model's documents belong to organizations
 * @param writeMode INDEX (replace) or MERGE (partial)
 * @param source    where the rows come from
 * @param fields    slot mappings
 * @param target    index and strategy
 * @param tuning    bounds
 */
public record JobSpec(String name, String model, Ownership ownership, WriteMode writeMode, SourceSpec source,
                      List<FieldMapping> fields, JobTarget target, Tuning tuning) {

    public JobSpec {
        if (name == null || name.isBlank()) {
            throw new InvalidJobException("a job needs a name");
        }
        if (model == null || model.isBlank()) {
            throw new InvalidJobException("job " + name + ": model is required");
        }
        if (ownership == null) {
            throw new InvalidJobException("job " + name + ": ownership is required (TENANT, TENANT_OR_SHARED, OWNER or SYSTEM)");
        }
        if (source == null || target == null) {
            throw new InvalidJobException("job " + name + ": source and target are required");
        }
        writeMode = writeMode == null ? WriteMode.INDEX : writeMode;
        fields = fields == null ? List.of() : List.copyOf(fields);
        tuning = tuning == null ? Tuning.defaults() : tuning;
        model = model.trim().toUpperCase(Locale.ROOT);
    }
}
