package com.railcab.reports.datasources.postgres.query;

import java.util.List;

/**
 * A SQL fragment with its positional ({@code ?}) parameters. Filter values are always bound, never concatenated.
 */
public record PostgresStatement(String sql, List<Object> params) {

    public static final PostgresStatement EMPTY = new PostgresStatement("", List.of());

    public PostgresStatement {
        params = params == null ? List.of() : List.copyOf(params);
    }

    public boolean isEmpty() {
        return sql == null || sql.isBlank();
    }
}
