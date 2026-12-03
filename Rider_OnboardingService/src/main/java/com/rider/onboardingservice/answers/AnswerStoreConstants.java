package com.rider.onboardingservice.answers;

import java.util.Set;

/** Fixed naming and paging values of the per-type SQL answer tables. */
public final class AnswerStoreConstants {

    /** Prefix of each onboarding type's answer table. */
    public static final String TABLE_PREFIX = "onboarding_answers_";
    /** The table's own key column. */
    public static final String COLUMN_SUBMISSION_ID = "submission_id";
    /** The table's own column holding the form version the row was written with. */
    public static final String COLUMN_SCHEMA_VERSION = "schema_version";
    /** The table's own column holding when the row was last written. */
    public static final String COLUMN_UPDATED_AT = "updated_at";
    /** Column names the table uses itself, so no field may take them (see {@link AnswerColumnNames}). */
    public static final Set<String> RESERVED_COLUMNS = Set.of(COLUMN_SUBMISSION_ID, COLUMN_SCHEMA_VERSION, COLUMN_UPDATED_AT);
    /** Put in front of a field key whose name is one of {@link #RESERVED_COLUMNS}: a key {@code updated_at} gets column {@code field_updated_at}. */
    public static final String RESERVED_KEY_PREFIX = "field_";
    /**
     * Prefix of every answer column in tables created before the plain naming ({@code f_full_name}). Only used to keep
     * writing to such a table when it still held rows and was therefore not recreated (see {@link SqlSubmissionAnswerStore}).
     */
    public static final String LEGACY_COLUMN_PREFIX = "f_";
    /** Table comment marking a table created with the plain column naming; a table without it is a legacy one. */
    public static final String TABLE_MARKER = "onboarding-answers:v2";
    /** PostgreSQL identifier length limit. */
    public static final int MAX_IDENTIFIER = 63;
    /** Submissions copied per page when backfilling a new answer table. */
    public static final int BACKFILL_PAGE = 500;

    private AnswerStoreConstants() {
    }
}
