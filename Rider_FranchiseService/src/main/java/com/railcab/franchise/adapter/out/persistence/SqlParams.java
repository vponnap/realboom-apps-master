package com.railcab.franchise.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

/** Builds the named parameters the stores share: every query starts from the organization. */
final class SqlParams {

    /** Name of the organization parameter ({@code :t}) every query filters on. */
    static final String TENANT = "t";

    private SqlParams() {
    }

    /** A parameter set that already holds the organization. */
    static MapSqlParameterSource tenant(String tenantId) {
        return new MapSqlParameterSource().addValue(TENANT, tenantId);
    }

    /** The text with the characters LIKE treats specially made literal; use with {@code escape '!'}. */
    static String likeEscaped(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    /** The clock's moment as the timestamp the {@code timestamp(6)} columns hold. */
    static Timestamp now(Clock clock) {
        return Timestamp.from(clock.instant());
    }
}
