package com.railcab.searchsync.domain.rules;

import com.railcab.searchsync.domain.error.InvalidJobException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validation of the names and fragments that end up inside a query. Dynamic values are always bound; these checks cover
 * the few parts that cannot be bound (table and column names, an operator-written SELECT or WHERE fragment), so that a
 * misconfigured or tampered job definition cannot smuggle in a second statement.
 */
public final class Identifiers {

    private static final Pattern SQL_IDENTIFIER = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?$");
    private static final Pattern FIELD_PATH = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*$");
    private static final Pattern FORBIDDEN_WORDS = Pattern.compile(
            "(?i)\\b(insert|update|delete|drop|alter|truncate|grant|revoke|create|merge|call|exec|execute|into|copy)\\b");
    private static final Pattern SELECT_START = Pattern.compile("(?is)^\\s*(select|with)\\b.*");

    private Identifiers() {
    }

    /** A table or column name, optionally schema-qualified, made of letters, digits and underscores. */
    public static String sqlIdentifier(String value, String what) {
        if (value == null || !SQL_IDENTIFIER.matcher(value).matches()) {
            throw new InvalidJobException(what + " is not a plain SQL identifier: '" + value + "'");
        }
        return value;
    }

    /** A column of a result set (no schema qualifier). */
    public static String sqlColumn(String value, String what) {
        if (value == null || value.contains(".") || !SQL_IDENTIFIER.matcher(value).matches()) {
            throw new InvalidJobException(what + " is not a plain column name: '" + value + "'");
        }
        return value;
    }

    /** A document field path (dot separated names). */
    public static String fieldPath(String value, String what) {
        if (value == null || !FIELD_PATH.matcher(value).matches()) {
            throw new InvalidJobException(what + " is not a plain field path: '" + value + "'");
        }
        return value;
    }

    /** An operator-written SELECT: a single read statement, no semicolon, comment or data-changing keyword. */
    public static String selectStatement(String sql, String what) {
        String checked = staticFragment(sql, what);
        if (!SELECT_START.matcher(checked).matches()) {
            throw new InvalidJobException(what + " must be a SELECT");
        }
        return checked;
    }

    /** An operator-written WHERE fragment: no semicolon, comment or data-changing keyword. */
    public static String whereFragment(String sql, String what) {
        return staticFragment(sql, what);
    }

    private static String staticFragment(String sql, String what) {
        if (sql == null || sql.isBlank()) {
            throw new InvalidJobException(what + " is empty");
        }
        String lower = sql.toLowerCase(Locale.ROOT);
        if (lower.contains(";") || lower.contains("--") || lower.contains("/*")) {
            throw new InvalidJobException(what + " must be one statement without comments or semicolons");
        }
        if (FORBIDDEN_WORDS.matcher(sql).find()) {
            throw new InvalidJobException(what + " must only read (found a data-changing keyword)");
        }
        return sql.trim();
    }
}
