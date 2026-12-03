package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.reconciliation.MismatchType;
import com.railcab.franchise.domain.reconciliation.ReconciliationConstants;
import com.railcab.franchise.domain.reconciliation.ReconciliationRun;
import com.railcab.franchise.domain.reconciliation.ReconciliationRunStatus;
import com.railcab.franchise.domain.reconciliation.SaleReconciler;
import com.railcab.franchise.domain.reconciliation.SaleReconciliationStore;

/**
 * {@link SaleReconciliationStore} on {@code sale_reconciliation_run}, {@code _vertical} and {@code _mismatch} (V29). The claim is
 * one upsert, so two instances racing for the same (organization, day) cannot both win; a finished check replaces the run's lines
 * in one transaction. Every statement filters on the organization except the scan for organizations with failed runs.
 */
@Repository
class JdbcSaleReconciliationStore implements SaleReconciliationStore {

    private static final String RUN_COLUMNS = "id, tenant_id, business_day, status, attempts, started_at, finished_at, franchise_events,"
            + " wallet_events, matched, mismatches, truncated, failure_reason";

    private static final RowMapper<ReconciliationRun> RUN = (rs, n) -> new ReconciliationRun(rs.getString("id"), rs.getString("tenant_id"),
            rs.getDate("business_day").toLocalDate(), ReconciliationRunStatus.valueOf(rs.getString("status")), rs.getInt("attempts"),
            rs.getTimestamp("started_at").toInstant(), rs.getTimestamp("finished_at") == null ? null : rs.getTimestamp("finished_at").toInstant(),
            rs.getInt("franchise_events"), rs.getInt("wallet_events"), rs.getInt("matched"), rs.getInt("mismatches"), rs.getBoolean("truncated"),
            rs.getString("failure_reason"));

    private static final RowMapper<SaleReconciler.VerticalTotal> VERTICAL = (rs, n) -> new SaleReconciler.VerticalTotal(rs.getString("vertical"),
            rs.getInt("franchise_count"), rs.getBigDecimal("franchise_gross"), rs.getInt("wallet_count"), rs.getBigDecimal("wallet_gross"),
            rs.getInt("matched"), rs.getInt("mismatched"));

    private static final RowMapper<SaleReconciler.Mismatch> MISMATCH = (rs, n) -> new SaleReconciler.Mismatch(rs.getString("event_id"),
            rs.getString("vertical"), MismatchType.valueOf(rs.getString("mismatch_type")), rs.getBigDecimal("franchise_gross"),
            rs.getBigDecimal("wallet_gross"), rs.getString("detail"));

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    JdbcSaleReconciliationStore(NamedParameterJdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public Optional<String> claim(String tenantId, LocalDate day, String newId, Instant now, Instant leaseUntil, Instant recheckBefore) {
        return jdbc.queryForList("""
                insert into sale_reconciliation_run (id, tenant_id, business_day, status, attempts, started_at, lease_until)
                values (:id, :t, :day, 'RUNNING', 1, :now, :lease)
                on conflict (tenant_id, business_day) do update set
                    status = 'RUNNING', attempts = sale_reconciliation_run.attempts + 1, started_at = excluded.started_at,
                    lease_until = excluded.lease_until
                where (sale_reconciliation_run.status <> 'RUNNING' or sale_reconciliation_run.lease_until < :now)
                  and (sale_reconciliation_run.status in ('FAILED', 'RUNNING') or sale_reconciliation_run.started_at < :recheck)
                returning id""",
                tenant(tenantId).addValue("id", newId).addValue("day", Date.valueOf(day)).addValue("now", Timestamp.from(now))
                        .addValue("lease", Timestamp.from(leaseUntil)).addValue("recheck", Timestamp.from(recheckBefore)), String.class)
                .stream().findFirst();
    }

    @Override
    public void complete(String tenantId, String runId, SaleReconciler.Result result, int maxStoredMismatches, Instant finishedAt) {
        transaction.executeWithoutResult(status -> {
            MapSqlParameterSource run = tenant(tenantId).addValue("run", runId);
            jdbc.update("delete from sale_reconciliation_vertical where tenant_id = :t and run_id = :run", run);
            jdbc.update("delete from sale_reconciliation_mismatch where tenant_id = :t and run_id = :run", run);
            jdbc.batchUpdate("""
                    insert into sale_reconciliation_vertical (run_id, tenant_id, vertical, franchise_count, franchise_gross, wallet_count,
                                                              wallet_gross, matched, mismatched)
                    values (:run, :t, :vertical, :fc, :fg, :wc, :wg, :matched, :mismatched)""",
                    result.verticals().stream().map(v -> tenant(tenantId).addValue("run", runId).addValue("vertical", v.vertical())
                            .addValue("fc", v.franchiseCount()).addValue("fg", v.franchiseGross()).addValue("wc", v.walletCount())
                            .addValue("wg", v.walletGross()).addValue("matched", v.matched()).addValue("mismatched", v.mismatched()))
                            .toArray(MapSqlParameterSource[]::new));
            jdbc.batchUpdate("""
                    insert into sale_reconciliation_mismatch (run_id, tenant_id, event_id, vertical, mismatch_type, franchise_gross,
                                                              wallet_gross, detail)
                    values (:run, :t, :event, :vertical, :type, :fg, :wg, :detail)
                    on conflict (run_id, event_id) do nothing""",
                    result.mismatches().stream().limit(maxStoredMismatches).map(m -> tenant(tenantId).addValue("run", runId)
                            .addValue("event", m.eventId()).addValue("vertical", m.vertical()).addValue("type", m.type().name())
                            .addValue("fg", m.franchiseGross()).addValue("wg", m.walletGross()).addValue("detail", text(m.detail())))
                            .toArray(MapSqlParameterSource[]::new));
            jdbc.update("""
                    update sale_reconciliation_run set status = :status, finished_at = :finished, lease_until = null,
                        franchise_events = :fe, wallet_events = :we, matched = :matched, mismatches = :mismatches, truncated = :truncated,
                        failure_reason = null
                    where tenant_id = :t and id = :run""",
                    run.addValue("status", (result.agrees() ? ReconciliationRunStatus.MATCHED : ReconciliationRunStatus.MISMATCHED).name())
                            .addValue("finished", Timestamp.from(finishedAt)).addValue("fe", result.franchiseEvents())
                            .addValue("we", result.walletEvents()).addValue("matched", result.matched())
                            .addValue("mismatches", result.mismatches().size()).addValue("truncated", result.truncated()));
        });
    }

    @Override
    public void fail(String tenantId, String runId, String reason, Instant finishedAt) {
        jdbc.update("""
                update sale_reconciliation_run set status = 'FAILED', finished_at = :finished, lease_until = null, failure_reason = :reason
                where tenant_id = :t and id = :run""",
                tenant(tenantId).addValue("run", runId).addValue("finished", Timestamp.from(finishedAt)).addValue("reason", text(reason)));
    }

    @Override
    public List<LocalDate> failedDays(String tenantId, LocalDate since) {
        return jdbc.queryForList("""
                select business_day from sale_reconciliation_run where tenant_id = :t and status = 'FAILED' and business_day >= :since
                order by business_day""", tenant(tenantId).addValue("since", Date.valueOf(since)), Date.class)
                .stream().map(Date::toLocalDate).toList();
    }

    @Override
    public List<String> tenantsWithFailedRuns(LocalDate since, int limit) {
        return jdbc.queryForList("""
                select distinct tenant_id from sale_reconciliation_run where status = 'FAILED' and business_day >= :since
                order by tenant_id limit :limit""", new MapSqlParameterSource("since", Date.valueOf(since)).addValue("limit", limit), String.class);
    }

    @Override
    public Paging.Result<ReconciliationRun> runs(String tenantId, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId).addValue("limit", page.size()).addValue("offset", page.offset());
        List<ReconciliationRun> rows = jdbc.query("select " + RUN_COLUMNS + " from sale_reconciliation_run where tenant_id = :t"
                + " order by business_day desc, id limit :limit offset :offset", params, RUN);
        Long total = jdbc.queryForObject("select count(*) from sale_reconciliation_run where tenant_id = :t", params, Long.class);
        return new Paging.Result<>(rows, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public Optional<ReconciliationRun> run(String tenantId, String runId) {
        return jdbc.query("select " + RUN_COLUMNS + " from sale_reconciliation_run where tenant_id = :t and id = :run",
                tenant(tenantId).addValue("run", runId), RUN).stream().findFirst();
    }

    @Override
    public List<SaleReconciler.VerticalTotal> verticals(String tenantId, String runId) {
        return jdbc.query("select * from sale_reconciliation_vertical where tenant_id = :t and run_id = :run order by vertical",
                tenant(tenantId).addValue("run", runId), VERTICAL);
    }

    @Override
    public Paging.Result<SaleReconciler.Mismatch> mismatches(String tenantId, String runId, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId).addValue("run", runId).addValue("limit", page.size()).addValue("offset", page.offset());
        List<SaleReconciler.Mismatch> rows = jdbc.query("select * from sale_reconciliation_mismatch where tenant_id = :t and run_id = :run"
                + " order by mismatch_type, event_id limit :limit offset :offset", params, MISMATCH);
        Long total = jdbc.queryForObject("select count(*) from sale_reconciliation_mismatch where tenant_id = :t and run_id = :run", params,
                Long.class);
        return new Paging.Result<>(rows, page.page(), page.size(), total == null ? 0 : total);
    }

    private static String text(String value) {
        return value == null || value.length() <= ReconciliationConstants.MAX_TEXT ? value : value.substring(0, ReconciliationConstants.MAX_TEXT);
    }
}
