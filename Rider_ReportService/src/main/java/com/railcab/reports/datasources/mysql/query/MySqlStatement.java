package com.railcab.reports.datasources.mysql.query;

import java.util.List;

/**
 * A SQL fragment with its positional ({@code ?}) parameters. Filter values are always bound, never concatenated.
 */
public record MySqlStatement(String sql, List<Object> params) {

    public static final MySqlStatement EMPTY = new MySqlStatement("", List.of());

    public MySqlStatement {
        params = params == null ? List.of() : List.copyOf(params);
    }

    public boolean isEmpty() {
        return sql == null || sql.isBlank();
    }
}
