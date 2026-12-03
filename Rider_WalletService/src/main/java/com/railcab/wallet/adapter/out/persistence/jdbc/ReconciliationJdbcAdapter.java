package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.adapter.out.persistence.PersistenceConstants;
import com.railcab.wallet.adapter.out.persistence.PersistenceSql;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.ReconciliationMismatch;
import com.railcab.wallet.domain.model.ReconciliationRun;
import com.railcab.wallet.domain.port.ReconciliationRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** PostgreSQL adapter of {@link ReconciliationRepository}: run storage and the invariant queries. */
@Component
public class ReconciliationJdbcAdapter implements ReconciliationRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ReconciliationJdbcAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void insert(ReconciliationRun run) {
        jdbc.update(PersistenceSql.RECON_INSERT, run.id(), JdbcValues.ts(run.startedAt()),
                JdbcValues.ts(run.finishedAt()), run.status().name(), run.accountsChecked(), run.mismatches().size(),
                write(run.mismatches()));
    }

    @Override
    public void update(ReconciliationRun run) {
        jdbc.update(PersistenceSql.RECON_UPDATE, JdbcValues.ts(run.finishedAt()), run.status().name(),
                run.accountsChecked(), run.mismatches().size(), write(run.mismatches()), run.id());
    }

    @Override
    public int countAccounts() {
        Integer count = jdbc.queryForObject(PersistenceSql.RECON_COUNT_ACCOUNTS, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public List<ReconciliationMismatch> accountBalanceMismatches() {
        return jdbc.query(PersistenceSql.RECON_ACCOUNT_BALANCES, (rs, n) -> new ReconciliationMismatch(
                PersistenceConstants.MISMATCH_ACCOUNT_BALANCE, rs.getString("account_no"),
                amount(rs.getBigDecimal("computed")), amount(rs.getBigDecimal("balance"))));
    }

    @Override
    public List<ReconciliationMismatch> journalImbalances() {
        return jdbc.query(PersistenceSql.RECON_JOURNALS, (rs, n) -> new ReconciliationMismatch(
                PersistenceConstants.MISMATCH_JOURNAL_BALANCE, rs.getString("id"),
                "debits=credits=" + amount(rs.getBigDecimal("total_amount")) + " lines>=2",
                "debits=" + amount(rs.getBigDecimal("debits")) + " credits=" + amount(rs.getBigDecimal("credits"))
                        + " lines=" + rs.getInt("lines")));
    }

    @Override
    public List<ReconciliationMismatch> globalImbalance() {
        return jdbc.query(PersistenceSql.RECON_GLOBAL, (rs, n) -> {
            BigDecimal debits = rs.getBigDecimal("debits");
            BigDecimal credits = rs.getBigDecimal("credits");
            return debits.compareTo(credits) == 0 ? null : new ReconciliationMismatch(
                    PersistenceConstants.MISMATCH_GLOBAL_BALANCE, PersistenceConstants.GLOBAL_REF, amount(debits),
                    amount(credits));
        }).stream().filter(java.util.Objects::nonNull).toList();
    }

    @Override
    public List<ReconciliationMismatch> lotRemainderMismatches() {
        return jdbc.query(PersistenceSql.RECON_LOTS, (rs, n) -> new ReconciliationMismatch(
                PersistenceConstants.MISMATCH_LOT_REMAINDER, rs.getString("account_no"),
                amount(rs.getBigDecimal("balance")), amount(rs.getBigDecimal("remaining"))));
    }

    @Override
    public List<ReconciliationMismatch> heldAllocationMismatches() {
        return jdbc.query(PersistenceSql.RECON_HELD, (rs, n) -> new ReconciliationMismatch(
                PersistenceConstants.MISMATCH_HELD_ALLOCATION, rs.getString("account_no"),
                amount(rs.getBigDecimal("balance")), amount(rs.getBigDecimal("held"))));
    }

    @Override
    public List<ReconciliationMismatch> pendingSettlementMismatches() {
        return jdbc.query(PersistenceSql.RECON_PENDING, (rs, n) -> new ReconciliationMismatch(
                PersistenceConstants.MISMATCH_PENDING_SETTLEMENT, rs.getString("account_no"),
                amount(rs.getBigDecimal("parked")), amount(rs.getBigDecimal("balance"))));
    }

    private static String amount(BigDecimal value) {
        return Money.rounded(value == null ? BigDecimal.ZERO : value).toString();
    }

    private String write(List<ReconciliationMismatch> mismatches) {
        try {
            return json.writeValueAsString(mismatches);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Mismatches are not serialisable", e);
        }
    }
}
