package com.rider.onboardingservice.answers;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * PostgreSQL implementation: one table per onboarding type, {@code onboarding_answers_<type>}, with a typed column per
 * schema field next to {@code submission_id}, {@code schema_version} and {@code updated_at}. Column names follow
 * {@link AnswerColumnNames} (a key {@code fullName} is stored in {@code full_name}); the owning field key is kept as each
 * column's comment so a key keeps its column across form versions.
 *
 * <p><b>What is written.</b> Only completed submissions: the callers save when a submission is submitted (after the
 * required-field check passed) or recorded as completed, never on a draft save; drafts live only in
 * {@code onboarding_submissions.answers}. A resubmit replaces the row ({@code insert ... on conflict (submission_id) do
 * update}). A row whose required answers are not all present is not written: a WARN names the table, the submission and
 * the missing columns (never a value).
 *
 * <p><b>Required fields are NOT NULL.</b> A required field's column is created {@code not null} and an optional one's
 * nullable. A required checkbox counts as answered when it is {@code false} (the submit check accepts it), and is stored
 * as {@code false}, not null. Two exceptions keep the store additive and never failing: a required column added to a table
 * that already has rows is added <i>nullable</i> (those rows have no value for it), and a {@code not null} column whose
 * field is no longer required, or no longer on the form being written, has the constraint dropped (relaxing it loses no
 * data, and keeping it would make every new row fail). A field that becomes required later keeps its nullable column.
 *
 * <p><b>Schema changes are additive and automatic.</b> Publishing a schema version creates the table if it is missing and
 * adds a column for every field that has none yet. A field that is removed from a later version keeps its column, and a
 * field whose type changes keeps its existing column type (a warning is logged), so no data is ever dropped or rewritten
 * by a form edit. Identifiers are built only from {@code [a-z0-9_]} and always quoted, and the field key put in a column
 * comment is quoted by PostgreSQL itself ({@code format('%L')}), so nothing from an admin can alter the SQL.
 *
 * <p><b>Legacy tables.</b> A table created by the earlier naming ({@code f_<key>} columns) carries no
 * {@link AnswerStoreConstants#TABLE_MARKER} comment. Migration V8 drops such tables when they are empty, so they are
 * recreated with the plain naming; one that still held rows is kept and written in its own naming ({@code f_<key>}, new
 * fields too), so saves keep working and no data moves. A WARN at sync says so.
 *
 * <p>Everything runs after the caller's transaction has committed and in a transaction of its own, and failures are logged
 * (table, columns, exception type and SQL state, never the message, which can quote answers) and swallowed: the JSON copy
 * on the submission is the source of truth, and an applicant must never see an error because this mirror failed.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "onboarding.answers.store", havingValue = "sql", matchIfMissing = true)
public class SqlSubmissionAnswerStore implements SubmissionAnswerStore {

    private static final TypeReference<Map<String, Object>> ANSWERS_TYPE = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    /** "type:schemaVersion" to the table layout known to be current, so a save does not re-check the table. */
    private final Map<String, Layout> layouts = new ConcurrentHashMap<>();

    public SqlSubmissionAnswerStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager,
                                    ObjectMapper objectMapper, Clock clock) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** One answer column: the field it holds, its type, whether the form requires it and whether the column is NOT NULL. */
    record Column(String key, String name, FieldType type, boolean required, boolean notNull) {
    }

    /** A table and the columns of the form being written, in form order. */
    record Layout(String table, List<Column> columns) {

        List<String> names() {
            return columns.stream().map(Column::name).toList();
        }
    }

    // ---- SubmissionAnswerStore ------------------------------------------------------------------------------------

    @Override
    public void syncSchema(String typeCode, OnboardingSchemaDefinition definition) {
        String table = AnswerColumnNames.tableName(typeCode);
        runAfterCommit(() -> ensureTable(typeCode, definition, null),
                error -> log.warn("Could not sync the answer table {}: {}", table, AnswerStoreErrors.describe(error)));
    }

    @Override
    public void save(String submissionId, String typeCode, int schemaVersion, Map<String, Object> answers,
                     OnboardingSchemaDefinition definition) {
        String table = AnswerColumnNames.tableName(typeCode);
        AtomicReference<Layout> layout = new AtomicReference<>();
        runAfterCommit(() -> {
            layout.set(ensureTable(typeCode, definition, schemaVersion));
            if (!upsert(layout.get(), submissionId, schemaVersion, answers)) {
                log.warn("Did not mirror submission {} into {}: required columns {} have no value",
                        submissionId, table, missingRequired(layout.get(), answers));
            }
        }, error -> log.warn("Could not mirror submission {} into {} (columns {}): {}", submissionId, table,
                layout.get() == null ? "not resolved" : layout.get().names(), AnswerStoreErrors.describe(error)));
    }

    // ---- table maintenance ----------------------------------------------------------------------------------------

    /** Creates the type's table when missing and adds the columns this definition needs; never drops a column. */
    private Layout ensureTable(String typeCode, OnboardingSchemaDefinition definition, Integer version) {
        String cacheKey = typeCode + ":" + version;
        if (version != null) {
            Layout known = layouts.get(cacheKey);
            if (known != null) {
                return known;
            }
        }
        String table = AnswerColumnNames.tableName(typeCode);
        List<SchemaField> fields = fields(definition);
        boolean[] created = {false};
        Layout layout = tx.execute(status -> {
            created[0] = createIfMissing(table);
            return syncColumns(table, fields);
        });
        if (created[0]) {
            backfill(typeCode, layout);
        }
        if (version != null) {
            layouts.put(cacheKey, layout);
        } else {
            // A newly published version may add columns: forget the cached layouts of this type so the next save re-reads.
            layouts.keySet().removeIf(k -> k.startsWith(typeCode + ":"));
        }
        return layout;
    }

    private boolean createIfMissing(String table) {
        boolean existed = Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists (select 1 from information_schema.tables where table_schema = current_schema() and table_name = ?)",
                Boolean.class, table));
        if (existed) {
            return false;
        }
        jdbc.execute("create table if not exists " + quote(table) + " ("
                + quote(AnswerStoreConstants.COLUMN_SUBMISSION_ID) + " varchar(64) primary key, "
                + quote(AnswerStoreConstants.COLUMN_SCHEMA_VERSION) + " integer not null, "
                + quote(AnswerStoreConstants.COLUMN_UPDATED_AT) + " timestamp not null default now())");
        jdbc.execute("comment on table " + quote(table) + " is '" + AnswerStoreConstants.TABLE_MARKER + "'");
        log.info("Created answer table {}", table);
        return true;
    }

    /** Existing column of the table: its type as PostgreSQL prints it, NOT NULL, and the field key recorded on it. */
    private record Existing(String type, boolean notNull, String owner) {
    }

    private Layout syncColumns(String table, List<SchemaField> fields) {
        Map<String, Existing> existing = new LinkedHashMap<>();
        jdbc.query("select a.attname, format_type(a.atttypid, a.atttypmod), a.attnotnull, col_description(a.attrelid, a.attnum) "
                        + "from pg_attribute a join pg_class c on c.oid = a.attrelid join pg_namespace n on n.oid = c.relnamespace "
                        + "where n.nspname = current_schema() and c.relname = ? and a.attnum > 0 and not a.attisdropped "
                        + "order by a.attnum",
                rs -> {
                    existing.put(rs.getString(1), new Existing(rs.getString(2), rs.getBoolean(3), rs.getString(4)));
                }, table);
        String comment = jdbc.queryForObject("select obj_description(c.oid, 'pg_class') from pg_class c "
                + "join pg_namespace n on n.oid = c.relnamespace where n.nspname = current_schema() and c.relname = ?", String.class, table);
        boolean legacy = !AnswerStoreConstants.TABLE_MARKER.equals(comment);
        boolean hasRows = Boolean.TRUE.equals(jdbc.queryForObject("select exists (select 1 from " + quote(table) + ")", Boolean.class));

        List<String> keys = fields.stream().map(SchemaField::getKey).toList();
        Map<String, String> owners = new LinkedHashMap<>();
        existing.forEach((name, column) -> {
            if (!AnswerStoreConstants.RESERVED_COLUMNS.contains(name)) {
                owners.put(name, column.owner());
            }
        });
        Map<String, String> nameByKey = legacy ? AnswerColumnNames.resolveLegacy(keys) : AnswerColumnNames.resolve(keys, owners);
        if (legacy) {
            log.warn("Answer table {} uses the earlier f_<key> column naming (it held rows when it would have been recreated); "
                    + "it keeps that naming", table);
        }

        Map<String, Boolean> requiredByName = new HashMap<>();
        List<Column> columns = new ArrayList<>();
        for (SchemaField field : fields) {
            String name = nameByKey.get(field.getKey());
            if (name == null || requiredByName.containsKey(name)) {
                continue;   // a legacy table's second key on the same column: the first one keeps it
            }
            FieldType type = field.getType() == null ? FieldType.TEXT : field.getType();
            requiredByName.put(name, field.isRequired());
            Existing present = existing.get(name);
            boolean notNull;
            if (present == null) {
                notNull = field.isRequired() && !hasRows;
                jdbc.execute("alter table " + quote(table) + " add column if not exists " + quote(name) + " " + sqlType(type)
                        + (notNull ? " not null" : ""));
                if (!legacy) {
                    String commentSql = jdbc.queryForObject("select format('comment on column %I.%I is %L', ?::text, ?::text, ?::text)",
                            String.class, table, name, field.getKey());
                    jdbc.execute(commentSql);
                }
                log.info("Added column {}.{} ({}{})", table, name, sqlType(type), notNull ? ", not null" : "");
            } else {
                notNull = present.notNull();
                if (!present.type().equalsIgnoreCase(sqlType(type))) {
                    log.warn("Column {}.{} of type {} is stored as {}; the column keeps its type.", table, name, type, present.type());
                }
            }
            columns.add(new Column(field.getKey(), name, type, field.isRequired(), notNull));
        }
        relaxNotNull(table, existing, requiredByName, columns);
        return new Layout(table, List.copyOf(columns));
    }

    /** Drops NOT NULL from answer columns this form does not require, so rows written with it can be inserted. */
    private void relaxNotNull(String table, Map<String, Existing> existing, Map<String, Boolean> requiredByName, List<Column> columns) {
        existing.forEach((name, column) -> {
            if (column.notNull() && !AnswerStoreConstants.RESERVED_COLUMNS.contains(name)
                    && !Boolean.TRUE.equals(requiredByName.get(name))) {
                jdbc.execute("alter table " + quote(table) + " alter column " + quote(name) + " drop not null");
                log.info("Column {}.{} is no longer required by the form; dropped its not null", table, name);
                columns.replaceAll(c -> c.name().equals(name) ? new Column(c.key(), c.name(), c.type(), c.required(), false) : c);
            }
        });
    }

    /** Copies the completed submissions already saved for this type (from before its table existed) into the new table. */
    private void backfill(String typeCode, Layout layout) {
        String after = "";
        int copied = 0;
        int incomplete = 0;
        while (true) {
            List<Map<String, Object>> page = jdbc.queryForList(
                    "select id, schema_version, answers::text as answers from onboarding_submissions "
                            + "where type_code = ? and status <> ? and id > ? order by id limit " + AnswerStoreConstants.BACKFILL_PAGE,
                    typeCode, SubmissionStatus.IN_PROGRESS.name(), after);
            if (page.isEmpty()) {
                break;
            }
            for (Map<String, Object> row : page) {
                try {
                    Map<String, Object> answers = objectMapper.readValue((String) row.get("answers"), ANSWERS_TYPE);
                    if (upsert(layout, (String) row.get("id"), ((Number) row.get("schema_version")).intValue(), answers)) {
                        copied++;
                    } else {
                        incomplete++;
                    }
                } catch (Exception ex) {
                    log.warn("Backfill skipped submission {} of {}: {}", row.get("id"), typeCode, AnswerStoreErrors.describe(ex));
                }
            }
            after = (String) page.get(page.size() - 1).get("id");
        }
        if (copied > 0 || incomplete > 0) {
            log.info("Copied {} existing submissions of {} into {}; skipped {} without all required answers",
                    copied, typeCode, layout.table(), incomplete);
        }
    }

    // ---- writing ----------------------------------------------------------------------------------------------------

    /** Inserts or replaces the row; returns false (writing nothing) when a required or NOT NULL column would be empty. */
    private boolean upsert(Layout layout, String submissionId, int schemaVersion, Map<String, Object> answers) {
        if (!missingRequired(layout, answers).isEmpty()) {
            return false;
        }
        List<String> names = new ArrayList<>(List.of(AnswerStoreConstants.COLUMN_SUBMISSION_ID,
                AnswerStoreConstants.COLUMN_SCHEMA_VERSION, AnswerStoreConstants.COLUMN_UPDATED_AT));
        List<Object> values = new ArrayList<>(List.of(submissionId, schemaVersion, Timestamp.from(clock.instant())));
        for (Column column : layout.columns()) {
            names.add(column.name());
            values.add(convert(column.type(), answers.get(column.key())));
        }
        tx.executeWithoutResult(status -> jdbc.update(upsertSql(layout.table(), names), values.toArray()));
        return true;
    }

    /** {@code insert into "t" ("a", ...) values (?, ...) on conflict (submission_id) do update set "b" = excluded."b", ...}. */
    static String upsertSql(String table, List<String> names) {
        StringBuilder sql = new StringBuilder("insert into ").append(quote(table)).append(" (");
        StringBuilder marks = new StringBuilder();
        StringBuilder set = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            String quoted = quote(names.get(i));
            sql.append(i == 0 ? "" : ", ").append(quoted);
            marks.append(i == 0 ? "?" : ", ?");
            if (i > 0) {
                set.append(i == 1 ? "" : ", ").append(quoted).append(" = excluded.").append(quoted);
            }
        }
        return sql.append(") values (").append(marks).append(") on conflict (")
                .append(quote(AnswerStoreConstants.COLUMN_SUBMISSION_ID)).append(") do update set ").append(set).toString();
    }

    /** Names of the required or NOT NULL columns whose answer is absent or does not fit the column. */
    private static List<String> missingRequired(Layout layout, Map<String, Object> answers) {
        return layout.columns().stream()
                .filter(c -> (c.required() || c.notNull()) && convert(c.type(), answers.get(c.key())) == null)
                .map(Column::name)
                .toList();
    }

    /** Turns a JSON answer into the value of its column's type; an answer that does not fit is null, never fails. */
    static Object convert(FieldType type, Object value) {
        if (value == null || (value instanceof String s && s.isBlank())) {
            return null;
        }
        try {
            return switch (type) {
                case NUMBER -> value instanceof Number n ? n.doubleValue() : Double.valueOf(value.toString().trim());
                case CURRENCY -> value instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : new BigDecimal(value.toString().trim());
                case CHECKBOX -> value instanceof Boolean b ? b : Boolean.valueOf(value.toString().trim());
                case DATE -> Date.valueOf(LocalDate.parse(value.toString().trim().substring(0, Math.min(10, value.toString().trim().length()))));
                default -> value.toString();
            };
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // ---- naming and types ------------------------------------------------------------------------------------------

    /** Every field of every step that has a key, in form order (a repeated key counts once, its first occurrence). */
    private static List<SchemaField> fields(OnboardingSchemaDefinition definition) {
        Map<String, SchemaField> byKey = new LinkedHashMap<>();
        if (definition != null && definition.getSteps() != null) {
            definition.getSteps().forEach(step -> {
                if (step.getFields() != null) {
                    step.getFields().stream()
                            .filter(f -> f.getKey() != null && !f.getKey().isBlank())
                            .forEach(f -> byKey.putIfAbsent(f.getKey(), f));
                }
            });
        }
        return List.copyOf(byKey.values());
    }

    private static String quote(String identifier) {
        return "\"" + identifier + "\"";
    }

    /** Column type of a field type, exactly as PostgreSQL's {@code format_type} prints it (used for the type-drift warning). */
    static String sqlType(FieldType type) {
        return switch (type) {
            case NUMBER -> "double precision";
            case CURRENCY -> "numeric(19,4)";
            case CHECKBOX -> "boolean";
            case DATE -> "date";
            default -> "text";
        };
    }

    // ---- running outside the caller's transaction --------------------------------------------------------------------

    private void runAfterCommit(Runnable work, java.util.function.Consumer<RuntimeException> onFailure) {
        Runnable safe = () -> {
            try {
                work.run();
            } catch (RuntimeException ex) {
                onFailure.accept(ex);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safe.run();
                }
            });
        } else {
            safe.run();
        }
    }
}
