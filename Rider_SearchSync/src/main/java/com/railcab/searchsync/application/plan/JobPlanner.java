package com.railcab.searchsync.application.plan;

import com.railcab.searchsync.domain.document.ModelOwnershipRules;
import com.railcab.searchsync.domain.document.SearchModels;
import com.railcab.searchsync.domain.document.SearchSlots;
import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.job.IndexCheck;
import com.railcab.searchsync.domain.job.IndexStrategy;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SyncConstants;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.domain.job.Transform;
import com.railcab.searchsync.domain.source.SourceCapability;
import com.railcab.searchsync.domain.source.SourceReaderFactory;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

/**
 * Validates a job definition and the run options before anything is read or written (the reference module's
 * {@code SyncOptions} idea, extended to the whole job). Every failure is an {@link InvalidJobException}, which the CLI
 * turns into exit code 2.
 */
public final class JobPlanner {

    private final SourceRegistry sources;
    private final Set<String> connections;
    private final Set<String> customTransformers;
    private final SyncSettings settings;

    public JobPlanner(SourceRegistry sources, Set<String> connections, Set<String> customTransformers,
                      SyncSettings settings) {
        this.sources = sources;
        this.connections = Set.copyOf(connections);
        this.customTransformers = Set.copyOf(customTransformers);
        this.settings = settings;
    }

    /**
     * Validates and plans a run.
     *
     * @throws InvalidJobException when the definition or the options are invalid
     */
    public Plan plan(JobSpec job, RunOptions options) {
        validateModelAndOwnership(job);
        SourceReaderFactory factory = validateSource(job);
        validateFields(job);
        validateTarget(job);
        validateOptions(job, options, factory);
        return new Plan(job, options, factory);
    }

    private void validateModelAndOwnership(JobSpec job) {
        if (!SearchModels.isKnown(job.model())) {
            throw new InvalidJobException("job " + job.name() + ": unknown model " + job.model() + " (SearchAPI models: "
                    + new java.util.TreeSet<>(SearchModels.KNOWN) + ")");
        }
        if (!ModelOwnershipRules.allowedFor(job.model()).contains(job.ownership())) {
            throw new InvalidJobException("job " + job.name() + ": model " + job.model() + " is synced with ownership "
                    + ModelOwnershipRules.allowedFor(job.model()) + ", not " + job.ownership());
        }
        boolean hasTenantColumn = job.source().tenant() != null && !job.source().tenant().isBlank();
        if (job.ownership().carriesOwnerKey() && !hasTenantColumn) {
            throw new InvalidJobException("job " + job.name() + ": ownership " + job.ownership()
                    + " needs source.tenant (the column that carries the owner key); refusing to run organization data without it");
        }
        if (!job.ownership().carriesOwnerKey() && hasTenantColumn) {
            throw new InvalidJobException("job " + job.name() + ": ownership SYSTEM must not declare source.tenant");
        }
    }

    private SourceReaderFactory validateSource(JobSpec job) {
        SourceReaderFactory factory = sources.require(job.source().type());
        if (!connections.contains(job.source().connection())) {
            throw new InvalidJobException("job " + job.name() + ": connection '" + job.source().connection()
                    + "' is not defined or has no url (check its environment variable); usable connections: " + connections);
        }
        factory.validate(job.source());
        return factory;
    }

    private void validateFields(JobSpec job) {
        if (job.fields().isEmpty()) {
            throw new InvalidJobException("job " + job.name() + ": no field mappings");
        }
        Set<String> seen = new HashSet<>();
        for (FieldMapping mapping : job.fields()) {
            String to = mapping.to();
            SearchSlots.Kind kind = SearchSlots.kindOf(to).orElseThrow(() -> new InvalidJobException(
                    "job " + job.name() + ": '" + to + "' is not a search slot (ownerKey is filled from source.tenant)"));
            if (!seen.add(to)) {
                throw new InvalidJobException("job " + job.name() + ": slot " + to + " is mapped twice");
            }
            if (kind.isInstant() && !mapping.transform().producesInstant() && mapping.transform() != Transform.CUSTOM
                    && mapping.transform() != Transform.CONSTANT) {
                throw new InvalidJobException("job " + job.name() + ": " + to + " is a date slot and needs transform TO_INSTANT or START_OF_DAY_UTC");
            }
            validateInputs(job, mapping);
        }
    }

    private void validateInputs(JobSpec job, FieldMapping mapping) {
        int inputs = mapping.from().size();
        boolean ok = switch (mapping.transform()) {
            case CONSTANT -> mapping.defaultValue() != null;
            case PHONE_DIGITS -> inputs == 1 || inputs == 2;
            case FULL_NAME -> inputs >= 1 && inputs <= 3;
            case CONCAT -> inputs >= 1;
            case LOOKUP -> inputs == 1 && !mapping.lookup().isEmpty();
            case CUSTOM -> mapping.custom() != null && customTransformers.contains(mapping.custom());
            default -> inputs == 1;
        };
        if (!ok) {
            throw new InvalidJobException("job " + job.name() + ": mapping " + mapping.to() + " with " + mapping.transform()
                    + " has an invalid source list " + mapping.from()
                    + (mapping.transform() == Transform.CUSTOM ? " or an unregistered transformer '" + mapping.custom() + "'" : ""));
        }
    }

    private void validateTarget(JobSpec job) {
        if (job.target().index() == null || job.target().index().isBlank()) {
            throw new InvalidJobException("job " + job.name() + ": target.index is required");
        }
        if (job.target().strategy() == IndexStrategy.REBUILD_ALIAS) {
            throw new InvalidJobException("job " + job.name() + ": strategy REBUILD_ALIAS is not implemented (the index is shared by "
                    + "every model; see docs/DESIGN.md section 12). Use IN_PLACE.");
        }
    }

    private void validateOptions(JobSpec job, RunOptions options, SourceReaderFactory factory) {
        SyncMode mode = options.mode();
        if (options.confirm() && mode != SyncMode.RECONCILE) {
            throw new InvalidJobException("--confirm only applies to --mode=RECONCILE");
        }
        if (options.tenant() != null && !job.ownership().carriesOwnerKey()) {
            throw new InvalidJobException("--tenant needs a job with a tenant column (job " + job.name() + " is SYSTEM)");
        }
        if (options.tenant() != null && options.tenant().isBlank()) {
            throw new InvalidJobException("--tenant must not be blank");
        }
        if (mode != SyncMode.DATE_RANGE && (options.from() != null || options.to() != null)) {
            throw new InvalidJobException("--from/--to need --mode=DATE_RANGE");
        }
        boolean needsUpdatedAt = mode.readsByUpdatedAt();
        if (needsUpdatedAt) {
            if (job.source().updatedAt() == null || job.source().updatedAt().isBlank()) {
                throw new InvalidJobException("job " + job.name() + ": " + mode + " needs source.updated-at");
            }
            requireCapability(job, factory, SourceCapability.UPDATED_AT_READ);
            if (job.source().indexCheck() == IndexCheck.ENFORCE && !factory.capabilities().contains(SourceCapability.INDEX_CHECK)) {
                throw new InvalidJobException("job " + job.name() + ": source type " + factory.type()
                        + " cannot verify a supporting index; set source.index-check: SKIP after checking it yourself");
            }
        }
        if (mode == SyncMode.DATE_RANGE) {
            validateRange(options);
        }
        if (mode == SyncMode.RECONCILE) {
            requireCapability(job, factory, SourceCapability.KEY_LOOKUP);
        }
        if (mode == SyncMode.PARITY && settings.paritySampleSize() > SyncConstants.MAX_PARITY_SAMPLE) {
            throw new InvalidJobException("parity.sample-size must be at most " + SyncConstants.MAX_PARITY_SAMPLE);
        }
    }

    private void requireCapability(JobSpec job, SourceReaderFactory factory, SourceCapability capability) {
        if (!factory.capabilities().contains(capability)) {
            throw new InvalidJobException("job " + job.name() + ": source type " + factory.type() + " lacks " + capability);
        }
    }

    private void validateRange(RunOptions options) {
        if (options.from() == null || options.to() == null) {
            throw new InvalidJobException("DATE_RANGE needs both --from and --to");
        }
        if (!options.from().isBefore(options.to())) {
            throw new InvalidJobException("--from must be before --to (--to is exclusive)");
        }
        Duration span = Duration.between(options.from(), options.to());
        if (span.compareTo(settings.maxDateRangeSpan()) > 0 || span.compareTo(SyncConstants.MIN_DATE_RANGE_SPAN) < 0) {
            throw new InvalidJobException("the date range must be between " + SyncConstants.MIN_DATE_RANGE_SPAN + " and "
                    + settings.maxDateRangeSpan() + " but is " + span);
        }
    }
}
