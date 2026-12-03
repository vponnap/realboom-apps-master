package com.railcab.reports.datasources.mysql.query;

import java.util.ArrayList;
import java.util.List;

/**
 * Quotes SQL identifiers (database, table, column) for MySQL. Identifiers can never be bound as parameters, so every one
 * that reaches a statement goes through here: embedded backticks are doubled and the name is always wrapped.
 */
public final class MySqlIdentifiers {

    private MySqlIdentifiers() {
    }

    /** Quotes a single identifier, e.g. {@code my`col} becomes {@code `my``col`}. */
    public static String quote(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("SQL identifier must not be blank");
        }
        return "`" + identifier.trim().replace("`", "``") + "`";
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

    /** {@code `database`.`table`}, or just {@code `table`} when no database is configured (the URL's default is used). */
    public static String qualifiedTable(String database, String table) {
        return database == null || database.isBlank() ? quote(table) : quote(database) + "." + quote(table);
    }
}
