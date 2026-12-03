package com.railcab.searchsync.config;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.JobTarget;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.job.SyncConstants;
import com.railcab.searchsync.domain.job.Tuning;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import com.railcab.searchsync.application.plan.JobCatalog;
import java.util.Map;

/** Maps the bound job properties onto validated domain definitions, applying defaults. */
public final class JobSpecMapper implements JobCatalog {

    private final Map<String, SearchSyncProperties.JobProps> jobs;
    private final String defaultIndex;

    public JobSpecMapper(Map<String, SearchSyncProperties.JobProps> jobs, String defaultIndex) {
        this.jobs = new TreeMap<>(jobs);
        this.defaultIndex = defaultIndex;
    }

    @Override
    public Set<String> names() {
        return jobs.keySet();
    }

    @Override
    public JobSpec require(String name) {
        SearchSyncProperties.JobProps props = jobs.get(name);
        if (props == null) {
            throw new InvalidJobException("no job named '" + name + "' (available: " + jobs.keySet() + ")");
        }
        return toSpec(name, props, defaultIndex);
    }

    /** Builds the domain definition of one job. */
    public static JobSpec toSpec(String name, SearchSyncProperties.JobProps props, String defaultIndex) {
        SearchSyncProperties.SourceProps source = props.source();
        SourceSpec sourceSpec = new SourceSpec(source.type(), source.connection(), source.entity(), source.query(), source.columns(),
                source.where(), source.key(), blankToNull(source.tenant()), blankToNull(source.updatedAt()), source.indexCheck(),
                source.archive() == null ? null : source.archive().entity(), source.options());
        List<FieldMapping> fields = new ArrayList<>();
        if (props.fields() != null) {
            for (SearchSyncProperties.FieldProps f : props.fields()) {
                fields.add(new FieldMapping(f.to(), f.from(), f.transform(), f.separator(), f.zone(),
                        f.keep() == null ? 0 : f.keep(), f.custom(), f.lookup(), f.defaultValue()));
            }
        }
        String index = props.target() == null || props.target().index() == null || props.target().index().isBlank()
                ? defaultIndex : props.target().index();
        JobTarget target = new JobTarget(index, props.target() == null ? null : props.target().strategy());
        return new JobSpec(name, props.model(), props.ownership(), props.writeMode(), sourceSpec, fields, target,
                tuning(props.tuning()));
    }

    private static Tuning tuning(SearchSyncProperties.TuningProps t) {
        if (t == null) {
            return Tuning.defaults();
        }
        Tuning d = Tuning.defaults();
        return new Tuning(
                t.chunkSize() == null ? d.chunkSize() : t.chunkSize(),
                t.fetchSize() == null ? d.fetchSize() : t.fetchSize(),
                t.maxBulkBytes() == null ? d.maxBulkBytes() : t.maxBulkBytes(),
                t.retryLimit() == null ? d.retryLimit() : t.retryLimit(),
                t.skipLimit() == null ? d.skipLimit() : t.skipLimit(),
                t.backoffInitial() == null ? SyncConstants.DEFAULT_BACKOFF_INITIAL : t.backoffInitial(),
                t.backoffMax() == null ? SyncConstants.DEFAULT_BACKOFF_MAX : t.backoffMax(),
                t.countTolerance() == null ? d.countTolerance() : t.countTolerance());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
