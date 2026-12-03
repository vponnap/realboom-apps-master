package com.railcab.reports.datasources.postgres.query;

import java.util.ArrayList;
import java.util.List;

/**
 * Quotes SQL identifiers (schema, table, column) for PostgreSQL. Identifiers can never be bound as parameters, so every
 * one that reaches a statement goes through here: embedded quotes are doubled and the name is always wrapped.
 */
public final class PostgresIdentifiers {

    private PostgresIdentifiers() {
    }

    /** Quotes a single identifier, e.g. {@code my"col} becomes {@code "my""col"}. */
    public static String quote(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("SQL identifier must not be blank");
        }
        return "\"" + identifier.trim().replace("\"", "\"\"") + "\"";
    }

    /** Quotes a possibly dot-separated reference such as {@code alias.column}, quoting every part. */
    public static String quoteReference(String reference) {
        if (reference == null || reference.isBlank()) {
            throw new IllegalArgumentException("SQL identifier must not be blank");
        }
        List<String> parts = new ArrayList<>();
        for (String part : reference.trim().split("\\.")) {
            parts.add(quote(part));
        }
        return String.join(".", parts);
    }

    /** Fully qualified table name: {@code "schema"."table"}. */
    public static String qualifiedTable(String schema, String table) {
        return quote(schema) + "." + quote(table);
    }
}
