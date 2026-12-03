package com.rider.admin.shared.persistence;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.shared.money.CurrencyStamped;
import com.rider.admin.shared.money.MoneyProperties;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Postgres {@link DocumentStore} (rider.admin.persistence.type=postgres). Each {@link DocumentTable}
 * model is one row per document: {@code id} + the whole object as jsonb in {@code doc}.
 *
 * <p>Serialization uses a private mapper that reads/writes FIELDS and ignores Jackson annotations, so
 * API-level annotations on the models (@JsonIgnore totpSecret, WRITE_ONLY hashedPassword, @JsonAlias...)
 * never change what is persisted. Instants are stored as epoch millis so range filters and ordering
 * are numeric.
 */
@Component
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "postgres")
public class JsonDocumentStore implements DocumentStore {

    static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .configure(MapperFeature.USE_ANNOTATIONS, false)
            .visibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
            .visibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY)
            .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, true)
            .configure(SerializationFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, false)
            .configure(DeserializationFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS, false)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .serializationInclusion(JsonInclude.Include.NON_NULL)
            .build();

    private final NamedParameterJdbcTemplate jdbc;
    private final MoneyProperties money;
    private final Map<Class<?>, Meta> metas = new ConcurrentHashMap<>();

    public JsonDocumentStore(NamedParameterJdbcTemplate jdbc, MoneyProperties money) {
        this.jdbc = jdbc;
        this.money = money;
    }

    @Override
    public <T> T save(T entity) {
        Meta meta = meta(entity.getClass());
        Instant now = Instant.now();
        if (entity instanceof CurrencyStamped stamped) {
            stamped.fillCurrencies(money.getCurrency());
        }
        try {
            if (meta.idField.get(entity) == null) {
                meta.idField.set(entity, UUID.randomUUID().toString());
            }
            for (Field created : meta.createdFields) {
                if (created.get(entity) == null) {
                    created.set(entity, now);
                }
            }
            for (Field modified : meta.modifiedFields) {
                modified.set(entity, now);
            }
            jdbc.update("INSERT INTO " + meta.table + " (id, doc, created_at, updated_at) "
                            + "VALUES (:id, CAST(:doc AS jsonb), now(), now()) "
                            + "ON CONFLICT (id) DO UPDATE SET doc = EXCLUDED.doc, updated_at = now()",
                    new MapSqlParameterSource()
                            .addValue("id", String.valueOf(meta.idField.get(entity)))
                            .addValue("doc", MAPPER.writeValueAsString(entity)));
            return entity;
        } catch (IllegalAccessException | JsonProcessingException e) {
            throw new IllegalStateException("Unable to save " + entity.getClass().getSimpleName(), e);
        }
    }

    @Override
    public <T> Optional<T> findById(Class<T> type, String id) {
        if (id == null) {
            return Optional.empty();
        }
        return jdbc.queryForList("SELECT doc::text FROM " + meta(type).table + " WHERE id = :id",
                        new MapSqlParameterSource("id", id), String.class)
                .stream().findFirst().map(doc -> read(type, doc));
    }

    @Override
    public <T> List<T> find(Class<T> type, DocQuery query, Sort sort, int limit, long offset) {
        Sql where = Sql.of(query);
        String sql = "SELECT doc::text FROM " + meta(type).table + " WHERE " + where.sql + orderBy(sort)
                + (limit > 0 ? " LIMIT " + limit + " OFFSET " + Math.max(0, offset) : "");
        return jdbc.queryForList(sql, where.params, String.class).stream().map(doc -> read(type, doc)).toList();
    }

    @Override
    public <T> Page<T> page(Class<T> type, DocQuery query, Pageable pageable) {
        long total = count(type, query);
        if (pageable.isUnpaged()) {
            return new PageImpl<>(find(type, query, pageable.getSort(), -1, 0), pageable, total);
        }
        return new PageImpl<>(find(type, query, pageable.getSort(), pageable.getPageSize(), pageable.getOffset()),
                pageable, total);
    }

    @Override
    public long count(Class<?> type, DocQuery query) {
        Sql where = Sql.of(query);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + meta(type).table + " WHERE " + where.sql,
                where.params, Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public long update(Class<?> type, DocQuery query, Map<String, Object> fields) {
        Meta meta = meta(type);
        Map<String, Object> patch = new LinkedHashMap<>(fields);
        for (Field modified : meta.modifiedFields) {
            patch.put(modified.getName(), Instant.now());
        }
        Sql where = Sql.of(query);
        where.params.addValue("patchDoc", toJson(patch));
        return jdbc.update("UPDATE " + meta.table + " SET doc = doc || CAST(:patchDoc AS jsonb), updated_at = now() WHERE "
                + where.sql, where.params);
    }

    @Override
    public long delete(Class<?> type, DocQuery query) {
        Sql where = Sql.of(query);
        return jdbc.update("DELETE FROM " + meta(type).table + " WHERE " + where.sql, where.params);
    }

    @Override
    public void deleteById(Class<?> type, String id) {
        jdbc.update("DELETE FROM " + meta(type).table + " WHERE id = :id", new MapSqlParameterSource("id", id));
    }

    @Override
    public List<Map.Entry<String, Long>> countBy(Class<?> type, String field, DocQuery query, int limit) {
        Sql where = Sql.of(query);
        String sql = "SELECT " + text(field) + " AS name, COUNT(*) AS cnt FROM " + meta(type).table
                + " WHERE " + where.sql + " GROUP BY 1 ORDER BY cnt DESC" + (limit > 0 ? " LIMIT " + limit : "");
        List<Map.Entry<String, Long>> out = new ArrayList<>();
        jdbc.query(sql, where.params, rs -> {
            out.add(new java.util.AbstractMap.SimpleEntry<>(rs.getString("name"), rs.getLong("cnt")));
        });
        return out;
    }

    // ── DocQuery -> SQL ──────────────────────────────────────────────────────

    /** Renders a DocQuery over the jsonb doc column. Field names are validated in DocQuery (code constants). */
    private static final class Sql {
        final MapSqlParameterSource params = new MapSqlParameterSource();
        String sql;
        private int n;

        static Sql of(DocQuery query) {
            Sql s = new Sql();
            s.sql = s.render(query);
            return s;
        }

        private String render(DocQuery query) {
            List<String> parts = new ArrayList<>();
            for (DocQuery.Clause c : query.clauses()) {
                parts.add(c.any() != null ? renderAny(c.any()) : renderClause(c));
            }
            return parts.isEmpty() ? "TRUE" : String.join(" AND ", parts);
        }

        private String renderAny(List<DocQuery> groups) {
            List<String> ors = new ArrayList<>();
            for (DocQuery g : groups) {
                ors.add("(" + render(g) + ")");
            }
            return "(" + String.join(" OR ", ors) + ")";
        }

        private String renderClause(DocQuery.Clause c) {
            String f = c.field();
            Object v = c.value();
            return switch (c.op()) {
                case EQ -> v == null ? text(f) + " IS NULL"
                        : "doc @> CAST(" + param(containmentJson(f, v)) + " AS jsonb)";
                case NE -> v == null ? text(f) + " IS NOT NULL"
                        : "NOT (doc @> CAST(" + param(containmentJson(f, v)) + " AS jsonb))";
                case IN -> {
                    Collection<?> values = (Collection<?>) v;
                    if (values.isEmpty()) yield "FALSE";
                    yield text(f) + " = ANY(" + param(values.stream().map(JsonDocumentStore::asText).toArray(String[]::new)) + ")";
                }
                case NOT_BLANK -> "COALESCE(" + text(f) + ", '') <> ''";
                case CONTAINS_IGNORE_CASE -> "POSITION(LOWER(" + param(String.valueOf(v)) + ") IN LOWER(COALESCE(" + text(f) + ", ''))) > 0";
                case GTE -> numeric(f) + " >= " + param(number(v));
                case GT -> numeric(f) + " > " + param(number(v));
                case LTE -> numeric(f) + " <= " + param(number(v));
                case LT -> numeric(f) + " < " + param(number(v));
            };
        }

        private String param(Object value) {
            String name = "p" + n++;
            params.addValue(name, value);
            return ":" + name;
        }

        private static String numeric(String field) {
            return "(" + text(field) + ")::numeric";
        }

        private static Object number(Object v) {
            return v instanceof Instant instant ? instant.toEpochMilli() : v;
        }
    }

    private static String text(String field) {
        return field.contains(".") ? "doc #>> '{" + field.replace('.', ',') + "}'" : "doc ->> '" + field + "'";
    }

    private static String json(String field) {
        return field.contains(".") ? "doc #> '{" + field.replace('.', ',') + "}'" : "doc -> '" + field + "'";
    }

    private static String asText(Object v) {
        return v instanceof Enum<?> e ? e.name() : String.valueOf(v);
    }

    private static String containmentJson(String path, Object value) {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> node = root;
        String[] parts = path.split("\\.");
        for (int i = 0; i < parts.length - 1; i++) {
            Map<String, Object> child = new LinkedHashMap<>();
            node.put(parts[i], child);
            node = child;
        }
        node.put(parts[parts.length - 1], value);
        return toJson(root);
    }

    private static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to serialize query value", e);
        }
    }

    private static <T> T read(Class<T> type, String doc) {
        try {
            return MAPPER.readValue(doc, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to read " + type.getSimpleName() + " document", e);
        }
    }

    private static String orderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return " ORDER BY created_at";
        }
        List<String> parts = new ArrayList<>();
        for (Sort.Order order : sort) {
            String property = order.getProperty();
            if (!property.matches("[A-Za-z0-9_.]+")) {
                throw new IllegalArgumentException("Invalid sort field: " + property);
            }
            parts.add(json(property) + (order.isAscending() ? " ASC NULLS FIRST" : " DESC NULLS LAST"));
        }
        return " ORDER BY " + String.join(", ", parts);
    }

    private Meta meta(Class<?> type) {
        return metas.computeIfAbsent(type, Meta::new);
    }

    private static final class Meta {
        final String table;
        final Field idField;
        final List<Field> createdFields = new ArrayList<>();
        final List<Field> modifiedFields = new ArrayList<>();

        Meta(Class<?> type) {
            DocumentTable table = type.getAnnotation(DocumentTable.class);
            if (table == null) {
                throw new IllegalArgumentException(type.getName() + " has no @DocumentTable");
            }
            this.table = table.value();
            Field id = null;
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field field : c.getDeclaredFields()) {
                    if (field.isAnnotationPresent(Id.class) || (id == null && field.getName().equals("id"))) {
                        field.setAccessible(true);
                        id = field;
                    }
                    if (field.isAnnotationPresent(CreatedDate.class) && field.getType() == Instant.class) {
                        field.setAccessible(true);
                        createdFields.add(field);
                    }
                    if (field.isAnnotationPresent(LastModifiedDate.class) && field.getType() == Instant.class) {
                        field.setAccessible(true);
                        modifiedFields.add(field);
                    }
                }
            }
            if (id == null || id.getType() != String.class) {
                throw new IllegalArgumentException(type.getName() + " needs a String id field");
            }
            this.idField = id;
        }
    }
}
