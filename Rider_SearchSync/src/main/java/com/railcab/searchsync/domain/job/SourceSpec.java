package com.railcab.searchsync.domain.job;

import com.railcab.searchsync.domain.error.InvalidJobException;
import java.util.List;
import java.util.Map;

/**
 * Where a job reads from.
 *
 * @param type          source type, resolved to a {@code SourceReaderFactory} ({@code mongodb}, {@code jdbc}, or an SPI type)
 * @param connection    name of a configured connection
 * @param entity        collection or table
 * @param query         JDBC only: a SELECT used instead of the table (wrapped in a subquery for keyset reading)
 * @param columns       JDBC table only: columns to select (empty = all)
 * @param where         static, operator-owned filter fragment (SQL) or JSON filter (MongoDB); never user input
 * @param key           unique, indexed, sortable key field/column used for keyset reading
 * @param tenant        field/column that carries the owner key; null for SYSTEM jobs
 * @param updatedAt     field/column holding the last-change time; needed by INCREMENTAL and DATE_RANGE
 * @param indexCheck    whether to verify a supporting source index for updated-at reads
 * @param archiveEntity optional archive collection/table with the same shape, read first
 * @param options       free-form options for SPI source types
 */
public record SourceSpec(String type, String connection, String entity, String query, List<String> columns,
                         String where, String key, String tenant, String updatedAt, IndexCheck indexCheck,
                         String archiveEntity, Map<String, String> options) {

    public SourceSpec {
        if (type == null || type.isBlank()) {
            throw new InvalidJobException("source.type is required");
        }
        if (connection == null || connection.isBlank()) {
            throw new InvalidJobException("source.connection is required");
        }
        if ((entity == null || entity.isBlank()) && (query == null || query.isBlank())) {
            throw new InvalidJobException("source needs an entity (collection/table) or a query");
        }
        if (key == null || key.isBlank()) {
            throw new InvalidJobException("source.key is required");
        }
        columns = columns == null ? List.of() : List.copyOf(columns);
        options = options == null ? Map.of() : Map.copyOf(options);
        indexCheck = indexCheck == null ? IndexCheck.ENFORCE : indexCheck;
    }

    /** True when the source is a custom query instead of a table/collection. */
    public boolean usesQuery() {
        return query != null && !query.isBlank();
    }

    /** True when an archive source is configured. */
    public boolean hasArchive() {
        return archiveEntity != null && !archiveEntity.isBlank();
    }

    /** The same source pointed at its archive entity. */
    public SourceSpec asArchive() {
        return new SourceSpec(type, connection, archiveEntity, null, columns, where, key, tenant, updatedAt, indexCheck,
                null, options);
    }
}
