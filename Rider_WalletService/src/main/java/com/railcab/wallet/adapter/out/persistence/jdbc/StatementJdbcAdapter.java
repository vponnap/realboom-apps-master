package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.application.port.StatementReadPort;
import com.railcab.wallet.domain.model.Direction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL statement read model. The running balance is a window function over the month's entries, so it is computed by
 * the database in the same snapshot as the rest of the statement.
 */
@Component
public class StatementJdbcAdapter implements StatementReadPort {

    private static final Logger log = LoggerFactory.getLogger(StatementJdbcAdapter.class);
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;

    public StatementJdbcAdapter(NamedParameterJdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public BigDecimal netBefore(UUID accountId, Direction normalSide, String app, Instant before) {
        MapSqlParameterSource p = new MapSqlParameterSource("account", accountId).addValue("normal", normalSide.name())
                .addValue("before", JdbcValues.ts(before));
        StringBuilder sql = new StringBuilder(StatementSql.NET_BEFORE);
        app(sql, p, app);
        BigDecimal net = jdbc.queryForObject(sql.toString(), p, BigDecimal.class);
        return net == null ? BigDecimal.ZERO : net;
    }

    @Override
    public Optional<BigDecimal> recordedBalanceBefore(UUID accountId, Instant before) {
        return jdbc.query(StatementSql.RECORDED_BEFORE, new MapSqlParameterSource("account", accountId)
                .addValue("before", JdbcValues.ts(before)), (rs, n) -> rs.getBigDecimal(1)).stream().findFirst();
    }

    @Override
    public List<Flow> flows(UUID accountId, String app, Instant from, Instant to) {
        MapSqlParameterSource p = range(accountId, from, to);
        StringBuilder sql = new StringBuilder(StatementSql.FLOWS);
        app(sql, p, app);
        sql.append(StatementSql.FLOWS_GROUP);
        return jdbc.query(sql.toString(), p, (rs, n) -> new Flow(rs.getString("journal_type"),
                Direction.valueOf(rs.getString("direction")), rs.getBigDecimal("amount"), rs.getLong("cnt")));
    }

    @Override
    public List<Row> lines(UUID accountId, Direction normalSide, String app, Instant from, Instant to,
                           BigDecimal opening, int offset, int limit) {
        MapSqlParameterSource p = range(accountId, from, to).addValue("normal", normalSide.name())
                .addValue("opening", opening).addValue("limit", limit).addValue("offset", offset);
        StringBuilder sql = new StringBuilder(StatementSql.LINES);
        app(sql, p, app);
        sql.append(StatementSql.LINES_TAIL);
        return jdbc.query(sql.toString(), p, (rs, n) -> new Row(JdbcValues.uuid(rs, "id"), JdbcValues.uuid(rs, "journal_id"),
                JdbcValues.instant(rs, "posted_at"), rs.getString("journal_type"),
                Direction.valueOf(rs.getString("direction")), rs.getBigDecimal("amount"), rs.getString("app_code"),
                rs.getString("description"), rs.getString("reference_type"), rs.getString("reference_id"),
                JdbcValues.uuid(rs, "reversal_of_journal_id"), rs.getString("status"), rs.getString("correlation_id"),
                metadata(rs.getString("metadata")), rs.getBigDecimal("running")));
    }

    @Override
    public List<MonthCount> activeMonths(UUID accountId, String zone) {
        return jdbc.query(StatementSql.ACTIVE_MONTHS, new MapSqlParameterSource("account", accountId).addValue("zone", zone),
                (rs, n) -> new MonthCount(rs.getString("month"), rs.getLong("cnt")));
    }

    @Override
    public List<MonthFlow> monthFlows(UUID accountId, String app, String zone, Instant from, Instant to) {
        MapSqlParameterSource p = range(accountId, from, to).addValue("zone", zone);
        StringBuilder sql = new StringBuilder(StatementSql.MONTH_FLOWS);
        app(sql, p, app);
        sql.append(StatementSql.MONTH_FLOWS_GROUP);
        return jdbc.query(sql.toString(), p, (rs, n) -> new MonthFlow(rs.getString("month"),
                Direction.valueOf(rs.getString("direction")), rs.getBigDecimal("amount"), rs.getLong("cnt")));
    }

    private static MapSqlParameterSource range(UUID accountId, Instant from, Instant to) {
        return new MapSqlParameterSource("account", accountId).addValue("from", JdbcValues.ts(from))
                .addValue("to", JdbcValues.ts(to));
    }

    private static void app(StringBuilder sql, MapSqlParameterSource p, String app) {
        if (app != null) {
            sql.append(StatementSql.APP_FILTER);
            p.addValue("app", app);
        }
    }

    /** The journal metadata of a franchise commission, or null (an unreadable value is logged, never fatal). */
    private Map<String, Object> metadata(String text) {
        if (text == null) {
            return null;
        }
        try {
            return json.readValue(text, MAP);
        } catch (JsonProcessingException e) {
            log.warn("wallet.statement.metadata.unreadable");
            return null;
        }
    }
}
