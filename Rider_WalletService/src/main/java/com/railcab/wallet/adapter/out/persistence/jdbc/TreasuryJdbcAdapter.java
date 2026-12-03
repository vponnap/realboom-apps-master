package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.TreasuryBalance;
import com.railcab.wallet.domain.model.TreasuryEntry;
import com.railcab.wallet.domain.model.TreasuryEntryKind;
import com.railcab.wallet.domain.port.TreasuryRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL adapter of {@link TreasuryRepository}. Changes are single conditional statements, so concurrent spends never overdraw. */
@Component
public class TreasuryJdbcAdapter implements TreasuryRepository {

    private final JdbcTemplate jdbc;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public TreasuryJdbcAdapter(JdbcTemplate jdbc, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.jdbc = jdbc;
    }

    @Override
    public List<TreasuryBalance> balances(String tenantId) {
        return jdbc.query("SELECT app_code, balance, updated_at FROM wallet_treasury WHERE tenant_id = ? ORDER BY app_code",
                (rs, n) -> new TreasuryBalance(rs.getString("app_code"), Money.of(rs.getBigDecimal("balance")), JdbcValues.instant(rs, "updated_at")), tenantId);
    }

    @Override
    public List<TreasuryEntry> entries(String tenantId, int limit) {
        return jdbc.query("SELECT id, app_code, kind, amount, balance_after, actor, note, reference, created_at FROM wallet_treasury_entry "
                        + "WHERE tenant_id = ? ORDER BY created_at DESC, id LIMIT ?",
                (rs, n) -> new TreasuryEntry(JdbcValues.uuid(rs, "id"), rs.getString("app_code"), TreasuryEntryKind.valueOf(rs.getString("kind")),
                        Money.of(rs.getBigDecimal("amount")), Money.of(rs.getBigDecimal("balance_after")), rs.getString("actor"),
                        rs.getString("note"), rs.getString("reference"), JdbcValues.instant(rs, "created_at")), tenantId, limit);
    }

    @Override
    public Optional<Money> change(String tenantId, String appCode, Money amount, boolean increase, String actor, String note,
                                  String reference, Instant at) {
        TreasuryEntryKind kind = increase ? TreasuryEntryKind.ALLOCATION : TreasuryEntryKind.REMOVAL;
        List<BigDecimal> done = jdbc.query("SELECT balance_after FROM wallet_treasury_entry WHERE tenant_id = ? AND kind = ? AND reference = ?",
                (rs, n) -> rs.getBigDecimal("balance_after"), tenantId, kind.name(), reference);
        if (!done.isEmpty()) {
            return Optional.of(Money.of(done.get(0)));
        }
        BigDecimal delta = increase ? amount.value() : amount.value().negate();
        if (!increase) {
            // Only an app that already has a budget can have it reduced; this never creates one.
            List<BigDecimal> reduced = jdbc.query("UPDATE wallet_treasury SET balance = balance + ?, updated_at = ? "
                            + "WHERE tenant_id = ? AND app_code = ? AND balance + ? >= 0 RETURNING balance",
                    (rs, n) -> rs.getBigDecimal("balance"), delta, JdbcValues.ts(at), tenantId, appCode, delta);
            if (reduced.isEmpty()) {
                return Optional.empty();
            }
            record(tenantId, appCode, kind, amount, reduced.get(0), actor, note, reference, at);
            return Optional.of(Money.of(reduced.get(0)));
        }
        List<BigDecimal> balance = jdbc.query("INSERT INTO wallet_treasury (tenant_id, app_code, balance, updated_at, balance_currency) VALUES (?,?,?,?,?) "
                        + "ON CONFLICT (tenant_id, app_code) DO UPDATE SET balance = wallet_treasury.balance + ?, updated_at = ? "
                        + "WHERE wallet_treasury.balance + ? >= 0 RETURNING balance",
                (rs, n) -> rs.getBigDecimal("balance"), tenantId, appCode, delta, JdbcValues.ts(at), currency,
                delta, JdbcValues.ts(at), delta);
        if (balance.isEmpty()) {
            return Optional.empty();
        }
        record(tenantId, appCode, kind, amount, balance.get(0), actor, note, reference, at);
        return Optional.of(Money.of(balance.get(0)));
    }

    @Override
    public Spend spend(String tenantId, String appCode, Money amount, String actor, String reference, Instant at) {
        Integer managed = jdbc.queryForObject("SELECT COUNT(*) FROM wallet_treasury WHERE tenant_id = ? AND app_code = ?", Integer.class, tenantId, appCode);
        if (managed == null || managed == 0) {
            return Spend.NOT_MANAGED;
        }
        List<BigDecimal> balance = jdbc.query("UPDATE wallet_treasury SET balance = balance - ?, updated_at = ? "
                        + "WHERE tenant_id = ? AND app_code = ? AND balance >= ? RETURNING balance",
                (rs, n) -> rs.getBigDecimal("balance"), amount.value(), JdbcValues.ts(at), tenantId, appCode, amount.value());
        if (balance.isEmpty()) {
            return Spend.INSUFFICIENT;
        }
        record(tenantId, appCode, TreasuryEntryKind.ISSUE, amount, balance.get(0), actor, null, reference, at);
        return Spend.SPENT;
    }

    private void record(String tenantId, String appCode, TreasuryEntryKind kind, Money amount, BigDecimal after, String actor,
                        String note, String reference, Instant at) {
        jdbc.update("INSERT INTO wallet_treasury_entry (id, tenant_id, app_code, kind, amount, balance_after, actor, note, reference, created_at, "
                        + "amount_currency, balance_after_currency) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)", UUID.randomUUID(), tenantId, appCode, kind.name(), amount.value(), after, actor, note,
                reference, JdbcValues.ts(at), currency, currency);
    }
}
