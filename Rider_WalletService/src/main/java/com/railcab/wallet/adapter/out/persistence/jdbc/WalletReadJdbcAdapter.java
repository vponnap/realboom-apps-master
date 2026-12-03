package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.common.money.MoneyAmount;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.view.AccountView;
import com.railcab.wallet.application.view.AgentCustomer;
import com.railcab.wallet.application.view.AgentLinkView;
import com.railcab.wallet.application.view.AllocationView;
import com.railcab.wallet.application.view.AppTotals;
import com.railcab.wallet.application.view.EntryView;
import com.railcab.wallet.application.view.JournalEntryLine;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.application.view.LotView;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.ReconciliationRunView;
import com.railcab.wallet.application.view.SettlementCell;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.ReconciliationMismatch;
import com.railcab.wallet.domain.model.ReconciliationRun;
import com.railcab.wallet.domain.model.ReconciliationStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL read model ({@link WalletReadPort}): plain SQL with dynamic filters and stable ordering. */
@Component
public class WalletReadJdbcAdapter implements WalletReadPort {

    private static final TypeReference<List<ReconciliationMismatch>> MISMATCHES = new TypeReference<>() {
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;

    public WalletReadJdbcAdapter(NamedParameterJdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<AppTotals> perApp(UUID accountId) {
        return jdbc.query(ReadSql.PER_APP, new MapSqlParameterSource("id", accountId), (rs, n) -> new AppTotals(
                rs.getString("app_code"), amount(rs, "total_credit"), amount(rs, "total_debit"),
                ViewFormat.time(JdbcValues.instant(rs, "last_entry_at"))));
    }

    @Override
    public PageResult<EntryView> entries(EntryFilter f, int page, int size) {
        MapSqlParameterSource p = new MapSqlParameterSource("account", f.accountId());
        StringBuilder where = new StringBuilder(ReadSql.ENTRY_FROM);
        optional(where, p, "e.app_code = :app", "app", f.appCode());
        optional(where, p, "e.direction = :direction", "direction", f.direction() == null ? null : f.direction().name());
        optional(where, p, "j.journal_type = :type", "type", f.journalType() == null ? null : f.journalType().name());
        window(where, p, "e.posted_at", f.from(), f.to());
        return page(ReadSql.ENTRY_SELECT + where + ReadSql.ENTRY_ORDER, ReadSql.COUNT + where, p, page, size,
                (rs, n) -> new EntryView(rs.getString("id"), rs.getString("journal_id"), rs.getString("journal_type"),
                        rs.getString("direction"), amount(rs, "amount"), rs.getString("app_code"),
                        amount(rs, "balance_after"), ViewFormat.time(JdbcValues.instant(rs, "posted_at")),
                        rs.getString("description"), rs.getString("reference_type"), rs.getString("reference_id"),
                        rs.getString("counterparty"), rs.getString("status")));
    }

    @Override
    public List<JournalEntryLine> journalLines(UUID journalId) {
        return jdbc.query(ReadSql.JOURNAL_LINES, new MapSqlParameterSource("id", journalId), (rs, n) ->
                new JournalEntryLine(rs.getString("account_id"), rs.getString("account_no"),
                        rs.getString("account_type"), rs.getString("owner_type"), rs.getString("owner_id"),
                        rs.getString("direction"), amount(rs, "amount"), rs.getString("app_code"),
                        amount(rs, "balance_after")));
    }

    @Override
    public List<LotView> lotsCreatedBy(UUID journalId) {
        return jdbc.query(ReadSql.LOTS_CREATED, new MapSqlParameterSource("id", journalId), (rs, n) ->
                new LotView(rs.getString("id"), rs.getString("source_app_code"), rs.getString("source_type"),
                        rs.getString("source_agent_id"), amount(rs, "original_amount"), amount(rs, "remaining_amount"),
                        ViewFormat.time(JdbcValues.instant(rs, "created_at"))));
    }

    @Override
    public List<AllocationView> allocationsOf(UUID journalId) {
        return jdbc.query(ReadSql.ALLOCATIONS, new MapSqlParameterSource("id", journalId), (rs, n) ->
                new AllocationView(rs.getString("lot_id"), rs.getString("source_app_code"),
                        rs.getString("source_agent_id"), amount(rs, "amount"), rs.getString("consuming_app_code")));
    }

    @Override
    public PageResult<JournalView> journals(JournalFilter f, int page, int size) {
        MapSqlParameterSource p = new MapSqlParameterSource("tenant", f.tenantId());
        StringBuilder where = new StringBuilder(ReadSql.JOURNAL_FROM);
        optional(where, p, "j.journal_type = :type", "type", f.type() == null ? null : f.type().name());
        optional(where, p, "j.app_code = :app", "app", f.appCode());
        optional(where, p, "j.status = :status", "status", f.status() == null ? null : f.status().name());
        if (f.customerUserId() != null) {
            where.append(String.format(ReadSql.JOURNAL_PARTY, OwnerType.CUSTOMER.name(), "customer"));
            p.addValue("customer", f.customerUserId());
        }
        if (f.agentUserId() != null) {
            where.append(String.format(ReadSql.JOURNAL_PARTY, OwnerType.AGENT.name(), "agent"));
            p.addValue("agent", f.agentUserId());
        }
        window(where, p, "j.posted_at", f.from(), f.to());
        return page(ReadSql.JOURNAL_COLUMNS + where + ReadSql.JOURNAL_ORDER, ReadSql.COUNT + where, p, page, size,
                (rs, n) -> JournalView.of(journal(rs), false));
    }

    @Override
    public PageResult<AccountView> accounts(AccountFilter f, int page, int size) {
        MapSqlParameterSource p = new MapSqlParameterSource("tenant", f.tenantId());
        StringBuilder where = new StringBuilder(ReadSql.ACCOUNT_FROM);
        optional(where, p, "owner_type = :ownerType", "ownerType", f.ownerType() == null ? null : f.ownerType().name());
        optional(where, p, "owner_id = :ownerId", "ownerId", f.ownerId());
        optional(where, p, "account_type = :type", "type", f.type() == null ? null : f.type().name());
        optional(where, p, "status = :status", "status", f.status() == null ? null : f.status().name());
        optional(where, p, "app_code = :app", "app", f.appCode());
        return page(ReadSql.ACCOUNT_COLUMNS + where + ReadSql.ACCOUNT_ORDER, ReadSql.COUNT + where, p, page, size,
                this::account);
    }

    @Override
    public List<AccountView> accountsOfOwner(String tenantId, String ownerId) {
        return jdbc.query(ReadSql.ACCOUNTS_OF_OWNER,
                new MapSqlParameterSource("tenant", tenantId).addValue("owner", ownerId), this::account);
    }

    @Override
    public PageResult<AgentCustomer> agentCustomers(String tenantId, String agentUserId, int page, int size) {
        MapSqlParameterSource p = new MapSqlParameterSource("tenant", tenantId).addValue("agent", agentUserId);
        return page(ReadSql.AGENT_CUSTOMERS, ReadSql.COUNT + ReadSql.AGENT_CUSTOMERS_FROM, p, page, size,
                (rs, n) -> new AgentCustomer(rs.getString("customer_user_id"), rs.getString("id"),
                        rs.getString("app_code"), rs.getString("source"),
                        ViewFormat.time(JdbcValues.instant(rs, "linked_at")), amount(rs, "loaded"),
                        amount(rs, "consumed"), amount(rs, "commission"), amount(rs, "balance")));
    }

    @Override
    public PageResult<AgentLinkView> links(LinkFilter f, int page, int size) {
        MapSqlParameterSource p = new MapSqlParameterSource("tenant", f.tenantId());
        StringBuilder where = new StringBuilder(ReadSql.LINK_FROM);
        optional(where, p, "customer_user_id = :customer", "customer", f.customerUserId());
        optional(where, p, "agent_user_id = :agent", "agent", f.agentUserId());
        optional(where, p, "status = :status", "status", f.status() == null ? null : f.status().name());
        return page("SELECT " + com.railcab.wallet.adapter.out.persistence.PersistenceSql.LINK_COLUMNS + where
                        + ReadSql.LINK_ORDER, ReadSql.COUNT + where, p, page, size,
                (rs, n) -> AgentLinkView.of(AgentLinkJdbcAdapter.ROW.mapRow(rs, n)));
    }

    @Override
    public java.util.Map<String, java.math.BigDecimal> walletBalances(String tenantId, java.util.Collection<String> userIds) {
        java.util.Map<String, java.math.BigDecimal> balances = new java.util.HashMap<>();
        if (userIds.isEmpty()) {
            return balances;
        }
        jdbc.query(ReadSql.WALLET_BALANCES, new MapSqlParameterSource("tenant", tenantId).addValue("ids", userIds),
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> balances.put(rs.getString("owner_id"),
                        rs.getBigDecimal("balance")));
        return balances;
    }

    @Override
    public List<UserFlow> userFlows(String tenantId, java.util.Collection<String> userIds, String appCode, Instant from,
                                    Instant to) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        MapSqlParameterSource p = new MapSqlParameterSource("tenant", tenantId).addValue("ids", userIds);
        StringBuilder sql = new StringBuilder(ReadSql.USER_FLOWS);
        if (appCode != null && !appCode.isBlank()) {
            sql.append(" AND e.app_code = :app");
            p.addValue("app", appCode);
        }
        window(sql, p, "e.posted_at", from, to);
        sql.append(ReadSql.USER_FLOWS_GROUP);
        return jdbc.query(sql.toString(), p, (rs, n) -> new UserFlow(rs.getString("owner_id"),
                JournalType.valueOf(rs.getString("journal_type")), Direction.valueOf(rs.getString("direction")),
                rs.getBigDecimal("amount")));
    }

    @Override
    public List<SystemTotal> systemTotals(String tenantId, Instant from, Instant to) {
        MapSqlParameterSource p = new MapSqlParameterSource("tenant", tenantId);
        StringBuilder sql = new StringBuilder(ReadSql.SYSTEM_TOTALS);
        window(sql, p, "e.posted_at", from, to);
        sql.append(ReadSql.SYSTEM_TOTALS_GROUP);
        return jdbc.query(sql.toString(), p, (rs, n) -> new SystemTotal(rs.getString("app_code"),
                AccountType.valueOf(rs.getString("account_type")), JournalType.valueOf(rs.getString("journal_type")),
                Direction.valueOf(rs.getString("direction")), rs.getBigDecimal("amount")));
    }

    @Override
    public List<SettlementCell> settlement(String tenantId, Instant from, Instant to) {
        MapSqlParameterSource p = new MapSqlParameterSource("tenant", tenantId);
        StringBuilder sql = new StringBuilder(ReadSql.SETTLEMENT);
        window(sql, p, "la.created_at", from, to);
        sql.append(ReadSql.SETTLEMENT_GROUP);
        return jdbc.query(sql.toString(), p, (rs, n) -> new SettlementCell(rs.getString("source_app_code"),
                rs.getString("consuming_app_code"), amount(rs, "amount")));
    }

    @Override
    public PartyTotals partyTotals(String tenantId) {
        Money customer = Money.ZERO;
        Money held = Money.ZERO;
        Money agentFloat = Money.ZERO;
        Money earnings = Money.ZERO;
        Money driverEarnings = Money.ZERO;
        Money driverDues = Money.ZERO;
        long customers = 0;
        long agents = 0;
        for (var row : jdbc.queryForList(ReadSql.PARTY_TOTALS, new MapSqlParameterSource("tenant", tenantId))) {
            Money total = Money.rounded((BigDecimal) row.get("total"));
            long count = ((Number) row.get("n")).longValue();
            switch (AccountType.valueOf((String) row.get("account_type"))) {
                case CUSTOMER_WALLET -> {
                    customer = total;
                    customers = count;
                }
                case CUSTOMER_HELD -> held = total;
                case AGENT_FLOAT -> {
                    agentFloat = total;
                    agents = count;
                }
                case AGENT_EARNINGS -> earnings = total;
                case DRIVER_EARNINGS -> driverEarnings = total;
                case DRIVER_DUES -> driverDues = total;
                default -> {
                    // system accounts are excluded by the query
                }
            }
        }
        return new PartyTotals(customer, held, agentFloat, earnings, customers, agents, driverEarnings, driverDues);
    }

    @Override
    public PageResult<ReconciliationRunView> reconciliationRuns(int page, int size) {
        return page(ReadSql.RUN_COLUMNS + ReadSql.RUN_ORDER, ReadSql.RUN_COUNT, new MapSqlParameterSource(), page,
                size, this::run);
    }

    @Override
    public Optional<ReconciliationRunView> lastReconciliation() {
        MapSqlParameterSource p = new MapSqlParameterSource("limit", 1).addValue("offset", 0);
        return jdbc.query(ReadSql.RUN_COLUMNS + ReadSql.RUN_ORDER, p, this::run).stream().findFirst();
    }

    // ------------------------------------------------------------------ helpers

    private <T> PageResult<T> page(String sql, String countSql, MapSqlParameterSource p, int page, int size,
                                   RowMapper<T> mapper) {
        Long total = jdbc.queryForObject(countSql, p, Long.class);
        p.addValue("limit", size).addValue("offset", (long) page * size);
        List<T> content = jdbc.query(sql, p, mapper);
        return PageResult.of(content, page, size, total == null ? 0 : total);
    }

    private static void optional(StringBuilder where, MapSqlParameterSource p, String clause, String name,
                                 Object value) {
        if (value != null) {
            where.append(" AND ").append(clause);
            p.addValue(name, value);
        }
    }

    private static void window(StringBuilder where, MapSqlParameterSource p, String column, Instant from, Instant to) {
        if (from != null) {
            where.append(" AND ").append(column).append(" >= :from");
            p.addValue("from", JdbcValues.ts(from));
        }
        if (to != null) {
            where.append(" AND ").append(column).append(" < :to");
            p.addValue("to", JdbcValues.ts(to));
        }
    }

    private static MoneyAmount amount(ResultSet rs, String column) throws SQLException {
        return ViewFormat.amount(rs.getBigDecimal(column));
    }

    private AccountView account(ResultSet rs, int n) throws SQLException {
        return new AccountView(rs.getString("id"), rs.getString("account_no"), rs.getString("owner_type"),
                rs.getString("owner_id"), rs.getString("account_type"), rs.getString("app_code"),
                rs.getString("normal_side"), amount(rs, "balance"), amount(rs, "credit_limit"),
                rs.getString("status"), ViewFormat.time(JdbcValues.instant(rs, "created_at")),
                ViewFormat.time(JdbcValues.instant(rs, "updated_at")));
    }

    private static Journal journal(ResultSet rs) throws SQLException {
        return new Journal(JdbcValues.uuid(rs, "id"), rs.getString("tenant_id"),
                JournalType.valueOf(rs.getString("journal_type")), rs.getString("idempotency_scope"),
                rs.getString("idempotency_key"), rs.getString("request_hash"), rs.getString("app_code"),
                rs.getString("initiated_by_user_id"), rs.getString("initiated_by_role"),
                rs.getString("subject_user_id"), rs.getString("reference_type"), rs.getString("reference_id"),
                JournalStatus.valueOf(rs.getString("status")), JdbcValues.uuid(rs, "reversal_of_journal_id"),
                JdbcValues.uuid(rs, "related_journal_id"), rs.getString("correlation_id"),
                rs.getString("description"), null, Money.of(rs.getBigDecimal("total_amount")),
                JdbcValues.instant(rs, "posted_at"));
    }

    private ReconciliationRunView run(ResultSet rs, int n) throws SQLException {
        List<ReconciliationMismatch> mismatches;
        try {
            mismatches = json.readValue(rs.getString("mismatches"), MISMATCHES);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored mismatches are unreadable", e);
        }
        return ReconciliationRunView.of(new ReconciliationRun(JdbcValues.uuid(rs, "id"),
                JdbcValues.instant(rs, "started_at"), JdbcValues.instant(rs, "finished_at"),
                ReconciliationStatus.valueOf(rs.getString("status")), rs.getInt("accounts_checked"), mismatches));
    }

    @Override
    public List<SaleRecord> sales(String tenantId, java.util.Collection<String> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(ReadSql.SALES_BY_EVENT, new MapSqlParameterSource("tenant", tenantId).addValue("events", eventIds), this::saleRecord);
    }

    @Override
    public List<SaleRecord> salesPostedBetween(String tenantId, Instant from, Instant to, int limit, long offset) {
        return jdbc.query(ReadSql.SALES_POSTED_BETWEEN, new MapSqlParameterSource("tenant", tenantId)
                .addValue("from", java.sql.Timestamp.from(from)).addValue("to", java.sql.Timestamp.from(to))
                .addValue("limit", limit).addValue("offset", offset), this::saleRecord);
    }

    private SaleRecord saleRecord(ResultSet rs, int n) throws SQLException {
        return new SaleRecord(rs.getString("reference_id"), rs.getString("reference_type"), rs.getString("status"),
                new BigDecimal(rs.getString("gross")), saleShares(rs.getString("shares")));
    }

    @Override
    public PageResult<OfflineHolding> offlineHoldings(String tenantId, String appCode, boolean heldOnly, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenant", tenantId).addValue("app", appCode)
                .addValue("heldOnly", heldOnly).addValue("limit", size).addValue("offset", (long) page * size);
        List<OfflineHolding> rows = jdbc.query(ReadSql.OFFLINE_HOLDINGS, params, (rs, n) -> new OfflineHolding(rs.getString("collector"),
                rs.getString("app_code"), rs.getBigDecimal("collected"), rs.getBigDecimal("handed_over"),
                rs.getTimestamp("last_at") == null ? null : rs.getTimestamp("last_at").toInstant()));
        Long total = jdbc.queryForObject(ReadSql.OFFLINE_HOLDINGS_COUNT, params, Long.class);
        return PageResult.of(rows, page, size, total == null ? 0 : total);
    }

    /** The shares the SALE journal keeps in its metadata ({@code shares}: party, userId, amount). */
    private List<SaleShareRecord> saleShares(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        try {
            List<SaleShareRecord> out = new java.util.ArrayList<>();
            for (var node : json.readTree(text)) {
                String userId = node.path("userId").asText("");
                out.add(new SaleShareRecord(node.path("party").asText(), userId.isEmpty() ? null : userId,
                        new BigDecimal(node.path("amount").asText("0"))));
            }
            return out;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("A SALE journal's shares could not be read", e);
        }
    }

    @Override
    public List<String> usersWithRideEarnings(String tenantId, int limit) {
        return jdbc.queryForList(ReadSql.USERS_WITH_RIDE_EARNINGS,
                new MapSqlParameterSource("tenant", tenantId).addValue("limit", limit), String.class);
    }

    @Override
    public List<String> usersWithRideEarningsAfter(String tenantId, String afterUserId, int limit) {
        return jdbc.queryForList(ReadSql.USERS_WITH_RIDE_EARNINGS_AFTER, new MapSqlParameterSource("tenant", tenantId)
                .addValue("after", afterUserId == null ? "" : afterUserId).addValue("limit", limit), String.class);
    }

    @Override
    public List<String> tenantsWithRideEarnings(int limit) {
        return jdbc.queryForList(ReadSql.TENANTS_WITH_RIDE_EARNINGS, new MapSqlParameterSource("limit", limit), String.class);
    }
}
