package com.railcab.searchsync.config;

import com.railcab.searchsync.domain.job.IndexCheck;
import com.railcab.searchsync.domain.job.IndexStrategy;
import com.railcab.searchsync.domain.job.Ownership;
import com.railcab.searchsync.domain.job.Transform;
import com.railcab.searchsync.domain.job.WriteMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * All configuration of the sync under the {@code searchsync} prefix: the target index, the named source connections, the
 * process-wide limits and the job definitions. Validated when the application starts; the finer, cross-field rules of a job
 * are checked by the job planner when that job is requested.
 *
 * @param index      target index settings
 * @param connections named source databases; secrets only through placeholders
 * @param retention  retention of the rejected-record rows
 * @param incremental incremental settings
 * @param dateRange  date-range settings
 * @param reconcile  reconcile safety limits
 * @param parity     parity check settings
 * @param jobs       job definitions by name
 */
@Validated
@ConfigurationProperties(prefix = "searchsync")
public record SearchSyncProperties(
        @Valid @DefaultValue IndexProps index,
        @DefaultValue Map<String, @Valid ConnectionProps> connections,
        @Valid @DefaultValue RetentionProps retention,
        @Valid @DefaultValue IncrementalProps incremental,
        @Valid @DefaultValue DateRangeProps dateRange,
        @Valid @DefaultValue ReconcileProps reconcile,
        @Valid @DefaultValue ParityProps parity,
        @DefaultValue Map<String, @Valid JobProps> jobs) {

    /** The target index. */
    public record IndexProps(@DefaultValue("railcab-search") @NotBlank String name, @DefaultValue("-1") @Min(-1) @Max(1024) int shards,
                             @DefaultValue("-1") @Min(-1) @Max(100) int replicas) {
    }

    /** One named source connection. */
    public record ConnectionProps(@NotBlank String type, String url, String username, String password, String database,
                                  String zone, @DefaultValue Map<String, String> options) {
    }

    /** Retention of rejected records. */
    public record RetentionProps(@DefaultValue("30") @Min(1) @Max(3650) int rejectedDays) {
    }

    /** Incremental settings. */
    public record IncrementalProps(@DefaultValue("10m") Duration overlap) {
    }

    /** Date-range settings. */
    public record DateRangeProps(@DefaultValue("31d") Duration maxSpan) {
    }

    /** Reconcile safety limits. */
    public record ReconcileProps(@DefaultValue("1000") @Min(1) @Max(1_000_000) int maxDeletions,
                                 @DefaultValue("0.10") @DecimalMin("0.0") @DecimalMax("1.0") double maxDeletionRatio) {
    }

    /** Parity settings. */
    public record ParityProps(@DefaultValue("200") @Min(1) @Max(5000) int sampleSize,
                              @DefaultValue("0.0") @DecimalMin("0.0") @DecimalMax("1.0") double tolerance) {
    }

    /** A job definition. */
    public record JobProps(@NotBlank String model, @NotNull Ownership ownership, WriteMode writeMode, @Valid @NotNull SourceProps source,
                           List<@Valid FieldProps> fields, @Valid TargetProps target, @Valid TuningProps tuning) {
    }

    /** Where a job reads from. */
    public record SourceProps(@NotBlank String type, @NotBlank String connection, String entity, String query, List<String> columns,
                              String where, @NotBlank String key, String tenant, String updatedAt, IndexCheck indexCheck,
                              @Valid ArchiveProps archive, Map<String, String> options) {
    }

    /** The archive source of a job. */
    public record ArchiveProps(@NotBlank String entity) {
    }

    /** One field mapping. */
    public record FieldProps(@NotBlank String to, List<String> from, Transform transform, String separator, String zone,
                             @Min(0) Integer keep, String custom, Map<String, String> lookup, String defaultValue) {
    }

    /** Where a job writes. */
    public record TargetProps(String index, IndexStrategy strategy) {
    }

    /** Tuning knobs; absent values take the defaults, bounds are enforced when the job is built. */
    public record TuningProps(Integer chunkSize, Integer fetchSize, Integer maxBulkBytes, Integer retryLimit, Integer skipLimit,
                              Duration backoffInitial, Duration backoffMax, Double countTolerance) {
    }
}
