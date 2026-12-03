package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.adapter.out.persistence.AmountCurrency;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.FloatTerms;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.PartnerFloat;
import com.railcab.wallet.domain.port.FloatTermsRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL adapter of {@link FloatTermsRepository} over {@code float_terms} joined to {@code ledger_account}. */
@Component
public class FloatTermsJdbcAdapter implements FloatTermsRepository {

    private static final String BELOW_ALERT_WHERE = " FROM ledger_account a JOIN float_terms t ON t.account_id = a.id "
            + "WHERE a.tenant_id = ? AND t.tenant_id = a.tenant_id AND a.account_type = 'AGENT_FLOAT' AND a.status = 'ACTIVE' "
            + "AND t.alert_threshold IS NOT NULL AND a.balance < t.alert_threshold";

    private final JdbcTemplate jdbc;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public FloatTermsJdbcAdapter(JdbcTemplate jdbc, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.jdbc = jdbc;
    }

    @Override
    public Optional<FloatTerms> find(String tenantId, UUID accountId) {
        return jdbc.query("SELECT account_id, tenant_id, alert_threshold, credit_limit_set_by, credit_limit_set_at, "
                        + "credit_limit_reason FROM float_terms WHERE account_id = ? AND tenant_id = ?",
                (rs, n) -> terms(rs), accountId, tenantId).stream().findFirst();
    }

    @Override
    public void saveAlertThreshold(String tenantId, UUID accountId, Money threshold, Instant now) {
        jdbc.update("INSERT INTO float_terms (account_id, tenant_id, alert_threshold, updated_at, alert_threshold_currency) "
                        + "VALUES (?, ?, ?, ?, ?) ON CONFLICT (account_id) DO UPDATE SET alert_threshold = EXCLUDED.alert_threshold, "
                        + "alert_threshold_currency = EXCLUDED.alert_threshold_currency, updated_at = EXCLUDED.updated_at",
                accountId, tenantId, threshold == null ? null : threshold.value(), JdbcValues.ts(now),
                AmountCurrency.of(threshold, currency));
    }

    @Override
    public void recordCreditLimit(String tenantId, UUID accountId, String setBy, String reason, Instant now) {
        jdbc.update("INSERT INTO float_terms (account_id, tenant_id, credit_limit_set_by, credit_limit_set_at, "
                        + "credit_limit_reason, updated_at) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (account_id) DO UPDATE SET "
                        + "credit_limit_set_by = EXCLUDED.credit_limit_set_by, credit_limit_set_at = EXCLUDED.credit_limit_set_at, "
                        + "credit_limit_reason = EXCLUDED.credit_limit_reason, updated_at = EXCLUDED.updated_at",
                accountId, tenantId, setBy, JdbcValues.ts(now), reason, JdbcValues.ts(now));
    }

    @Override
    public List<PartnerFloat> belowAlert(String tenantId, int offset, int limit) {
        return jdbc.query("SELECT a.id, a.account_no, a.owner_type, a.owner_id, a.account_type, a.app_code, a.tenant_id, "
                        + "a.normal_side, a.balance, a.credit_limit, a.status, a.version, a.created_at, a.updated_at, "
                        + "t.account_id, t.alert_threshold, t.credit_limit_set_by, t.credit_limit_set_at, t.credit_limit_reason"
                        + BELOW_ALERT_WHERE + " ORDER BY a.balance, a.id LIMIT ? OFFSET ?",
                (rs, n) -> new PartnerFloat(account(rs), terms(rs)), tenantId, limit, offset);
    }

    @Override
    public long countBelowAlert(String tenantId) {
        Long n = jdbc.queryForObject("SELECT COUNT(*)" + BELOW_ALERT_WHERE, Long.class, tenantId);
        return n == null ? 0 : n;
    }

    private static FloatTerms terms(ResultSet rs) throws SQLException {
        java.math.BigDecimal threshold = rs.getBigDecimal("alert_threshold");
        return new FloatTerms(JdbcValues.uuid(rs, "account_id"), rs.getString("tenant_id"),
                threshold == null ? null : Money.of(threshold), rs.getString("credit_limit_set_by"),
                JdbcValues.instant(rs, "credit_limit_set_at"),
                rs.getString("credit_limit_reason"));
    }

    private static Account account(ResultSet rs) throws SQLException {
        return new Account(JdbcValues.uuid(rs, "id"), rs.getString("account_no"), OwnerType.valueOf(rs.getString("owner_type")),
                rs.getString("owner_id"), AccountType.valueOf(rs.getString("account_type")), rs.getString("app_code"),
                rs.getString("tenant_id"), Direction.valueOf(rs.getString("normal_side")), Money.of(rs.getBigDecimal("balance")),
                Money.of(rs.getBigDecimal("credit_limit")), AccountStatus.valueOf(rs.getString("status")), rs.getLong("version"),
                JdbcValues.instant(rs, "created_at"), JdbcValues.instant(rs, "updated_at"));
    }
}
