package com.rider.admin.shared.persistence;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * Backend-neutral filter for a {@link DocumentStore}: the repositories build one of these and the
 * active store (Mongo or Postgres, see rider.admin.persistence.type) translates it -- to Criteria
 * for Mongo, to jsonb SQL for Postgres. Clauses are ANDed; {@link #anyOf} builds an OR group.
 * Field names are the model's Java field names; dots address nested objects ("surgeSettings.x").
 */
public final class DocQuery {

    public enum Op { EQ, NE, IN, NOT_BLANK, CONTAINS_IGNORE_CASE, GTE, GT, LTE, LT }

    /** One condition, or (when {@code any} is set) an OR of ANDed sub-queries. */
    public record Clause(Op op, String field, Object value, List<DocQuery> any) { }

    private final List<Clause> clauses = new ArrayList<>();

    private DocQuery() {
    }

    public static DocQuery all() {
        return new DocQuery();
    }

    public static DocQuery where(String field, Object value) {
        return all().eq(field, value);
    }

    /** Exact, type-aware match (strings, enums, booleans, numbers). A null value matches a missing/null field. */
    public DocQuery eq(String field, Object value) { return add(Op.EQ, field, value); }

    public DocQuery ne(String field, Object value) { return add(Op.NE, field, value); }

    /** Value is one of {@code values}. An empty collection matches nothing. */
    public DocQuery in(String field, Collection<?> values) {
        return add(Op.IN, field, values == null ? List.of() : List.copyOf(values));
    }

    /** Field is present and not an empty string (Mongo's ne(null).ne("")). */
    public DocQuery notBlank(String field) { return add(Op.NOT_BLANK, field, null); }

    /** Case-insensitive substring match -- replaces Criteria.regex(term, "i") on free-text search. */
    public DocQuery containsIgnoreCase(String field, String term) { return add(Op.CONTAINS_IGNORE_CASE, field, term); }

    public DocQuery gte(String field, Object value) { return add(Op.GTE, field, value); }
    public DocQuery gt(String field, Object value)  { return add(Op.GT, field, value); }
    public DocQuery lte(String field, Object value) { return add(Op.LTE, field, value); }
    public DocQuery lt(String field, Object value)  { return add(Op.LT, field, value); }

    /** OR of the given groups; each group is itself ANDed. */
    @SafeVarargs
    public final DocQuery anyOf(Consumer<DocQuery>... groups) {
        List<DocQuery> parts = new ArrayList<>();
        for (Consumer<DocQuery> group : groups) {
            DocQuery sub = new DocQuery();
            group.accept(sub);
            parts.add(sub);
        }
        clauses.add(new Clause(null, null, null, List.copyOf(parts)));
        return this;
    }

    public DocQuery copy() {
        DocQuery copy = new DocQuery();
        copy.clauses.addAll(clauses);
        return copy;
    }

    public List<Clause> clauses() {
        return List.copyOf(clauses);
    }

    private DocQuery add(Op op, String field, Object value) {
        if (field == null || !field.matches("[A-Za-z0-9_.]+")) {
            throw new IllegalArgumentException("Invalid document field: " + field);
        }
        clauses.add(new Clause(op, field, value, null));
        return this;
    }
}
