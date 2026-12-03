package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.adapter.out.persistence.AmountCurrency;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.domain.model.Alert;
import com.railcab.wallet.domain.model.AlertSettings;
import com.railcab.wallet.domain.model.AlertStatus;
import com.railcab.wallet.domain.model.AlertType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.AlertRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** PostgreSQL adapter of {@link AlertRepository}. */
@Component
public class AlertJdbcAdapter implements AlertRepository {

    private static final String ALERT_COLUMNS = "id, tenant_id, alert_type, dedupe_key, app_code, subject_ref, amount, message, "
            + "status, created_at, notified_at, acknowledged_by, acknowledged_at";
    private static final String SETTINGS_COLUMNS = "tenant_id, enabled, recipients, low_float_threshold, large_transfer_threshold, "
            + "large_transfer_cursor, updated_by, updated_at";

    private static final RowMapper<Alert> ALERT = (rs, n) -> new Alert(JdbcValues.uuid(rs, "id"), rs.getString("tenant_id"),
            AlertType.valueOf(rs.getString("alert_type")), rs.getString("dedupe_key"), rs.getString("app_code"),
            rs.getString("subject_ref"), money(rs.getBigDecimal("amount")), rs.getString("message"),
            AlertStatus.valueOf(rs.getString("status")), JdbcValues.instant(rs, "created_at"),
            JdbcValues.instant(rs, "notified_at"), rs.getString("acknowledged_by"), JdbcValues.instant(rs, "acknowledged_at"));

    private static final RowMapper<AlertSettings> SETTINGS = (rs, n) -> new AlertSettings(rs.getString("tenant_id"),
            rs.getBoolean("enabled"), recipients(rs.getString("recipients")), money(rs.getBigDecimal("low_float_threshold")),
            money(rs.getBigDecimal("large_transfer_threshold")), JdbcValues.instant(rs, "large_transfer_cursor"),
            rs.getString("updated_by"), JdbcValues.instant(rs, "updated_at"));

    private final JdbcTemplate jdbc;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public AlertJdbcAdapter(JdbcTemplate jdbc, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.jdbc = jdbc;
    }

    private static Money money(BigDecimal value) {
        return value == null ? null : Money.of(value);
    }

    private static List<String> recipients(String joined) {
        return joined == null || joined.isBlank() ? List.of() : Arrays.stream(joined.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @Override
    public boolean insert(Alert a) {
        return jdbc.update("INSERT INTO wallet_alert (" + ALERT_COLUMNS + ", amount_currency) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
                        + "ON CONFLICT (tenant_id, dedupe_key) DO NOTHING",
                a.id(), a.tenantId(), a.type().name(), a.dedupeKey(), a.appCode(), a.subjectRef(),
                a.amount() == null ? null : a.amount().value(), a.message(), a.status().name(), JdbcValues.ts(a.createdAt()),
                JdbcValues.ts(a.notifiedAt()), a.acknowledgedBy(), JdbcValues.ts(a.acknowledgedAt()),
                AmountCurrency.of(a.amount(), currency)) == 1;
    }

    @Override
    public List<Alert> list(String tenantId, AlertStatus status, int limit) {
        if (status == null) {
            return jdbc.query("SELECT " + ALERT_COLUMNS + " FROM wallet_alert WHERE tenant_id = ? ORDER BY created_at DESC, id LIMIT ?",
                    ALERT, tenantId, limit);
        }
        return jdbc.query("SELECT " + ALERT_COLUMNS + " FROM wallet_alert WHERE tenant_id = ? AND status = ? ORDER BY created_at DESC, id LIMIT ?",
                ALERT, tenantId, status.name(), limit);
    }

    @Override
    public java.util.Optional<Alert> find(String tenantId, UUID id) {
        return jdbc.query("SELECT " + ALERT_COLUMNS + " FROM wallet_alert WHERE tenant_id = ? AND id = ?", ALERT, tenantId, id).stream().findFirst();
    }

    @Override
    public long countOpen(String tenantId) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM wallet_alert WHERE tenant_id = ? AND status = 'OPEN'", Long.class, tenantId);
        return n == null ? 0 : n;
    }

    @Override
    public boolean acknowledge(String tenantId, UUID id, String by, Instant at) {
        return jdbc.update("UPDATE wallet_alert SET status = 'ACKNOWLEDGED', acknowledged_by = ?, acknowledged_at = ? "
                + "WHERE tenant_id = ? AND id = ? AND status = 'OPEN'", by, JdbcValues.ts(at), tenantId, id) == 1;
    }

    @Override
    public void markNotified(UUID id, Instant at) {
        jdbc.update("UPDATE wallet_alert SET notified_at = ? WHERE id = ?", JdbcValues.ts(at), id);
    }

    @Override
    public AlertSettings settings(String tenantId) {
        return jdbc.query("SELECT " + SETTINGS_COLUMNS + " FROM wallet_alert_settings WHERE tenant_id = ?", SETTINGS, tenantId)
                .stream().findFirst().orElse(null);
    }

    @Override
    public void saveSettings(AlertSettings s) {
        jdbc.update("INSERT INTO wallet_alert_settings (" + SETTINGS_COLUMNS + ", low_float_threshold_currency, "
                        + "large_transfer_threshold_currency) VALUES (?,?,?,?,?,?,?,?,?,?) "
                        + "ON CONFLICT (tenant_id) DO UPDATE SET enabled = EXCLUDED.enabled, recipients = EXCLUDED.recipients, "
                        + "low_float_threshold = EXCLUDED.low_float_threshold, large_transfer_threshold = EXCLUDED.large_transfer_threshold, "
                        + "low_float_threshold_currency = EXCLUDED.low_float_threshold_currency, "
                        + "large_transfer_threshold_currency = EXCLUDED.large_transfer_threshold_currency, "
                        + "updated_by = EXCLUDED.updated_by, updated_at = EXCLUDED.updated_at",
                s.tenantId(), s.enabled(), String.join(",", s.recipients()),
                s.lowFloatThreshold() == null ? null : s.lowFloatThreshold().value(),
                s.largeTransferThreshold() == null ? null : s.largeTransferThreshold().value(),
                JdbcValues.ts(s.largeTransferCursor()), s.updatedBy(), JdbcValues.ts(s.updatedAt()),
                AmountCurrency.of(s.lowFloatThreshold(), currency), AmountCurrency.of(s.largeTransferThreshold(), currency));
    }

    @Override
    public void advanceLargeTransferCursor(String tenantId, Instant cursor) {
        jdbc.update("UPDATE wallet_alert_settings SET large_transfer_cursor = ? WHERE tenant_id = ?", JdbcValues.ts(cursor), tenantId);
    }

    @Override
    public List<AlertSettings> enabledSettings() {
        return jdbc.query("SELECT " + SETTINGS_COLUMNS + " FROM wallet_alert_settings WHERE enabled = TRUE", SETTINGS);
    }
}
