package com.railcab.franchise.application;

import java.util.List;

import com.railcab.franchise.domain.location.LocationCsvParser;

/**
 * Bulk load of the shared places from a CSV (or the same rows as JSON). Everything is checked first; if any row is wrong nothing is
 * written, and a dry run never writes. An import is an upsert by country, type and code, so running the same file again changes
 * nothing, and a big file can be loaded as several smaller ones (parents already loaded are found by type and code).
 */
public interface LocationImportUseCase {

    /**
     * What is wrong with one row.
     *
     * @param row   the data row, counted from 1 (the header is not counted)
     * @param line  the line of the file the row starts on (the header is line 1)
     * @param field the column at fault, or null for the row as a whole
     */
    record RowError(int row, int line, String field, String message) {
    }

    /**
     * What an import did, or, for a dry run, what it would do.
     *
     * @param applied        true only when the rows were written (never for a dry run or when there are errors)
     * @param errorCount     all errors found; {@code errors} lists the first ones
     * @param errorsTruncated true when {@code errors} is shorter than {@code errorCount}
     */
    record Result(boolean dryRun, boolean applied, int totalRows, int created, int updated, int skipped, int errorCount,
                  boolean errorsTruncated, List<RowError> errors) {
    }

    /** @throws com.railcab.franchise.domain.FranchiseException (INVALID) when the file itself is unreadable or too big */
    Result importCsv(String tenantId, String actorUserId, String csv, boolean dryRun);

    Result importRows(String tenantId, String actorUserId, List<LocationCsvParser.Row> rows, boolean dryRun);
}
