package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.application.port.WalletReadinessPort;
import com.railcab.wallet.application.readiness.ReadinessSettings;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.WalletApp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static com.railcab.wallet.adapter.out.persistence.jdbc.ReadinessSql.*;

/**
 * PostgreSQL adapter of {@link WalletReadinessPort}. Plain reads in auto-commit (no transaction, no locks, no writes)
 * on its own {@link JdbcTemplate} whose statement timeout is the readiness time budget, so a slow query is cancelled by
 * the database instead of holding a pooled connection after the evaluation has given up on it.
 */
@Component
public class ReadinessJdbcAdapter implements WalletReadinessPort {

    /** Names of the per-app system account types, bound as the IN-list of the system-account count. */
    private static final List<String> PER_APP_SYSTEM_TYPES = Arrays.stream(AccountType.values())
            .filter(t -> t.ownerType() == OwnerType.SYSTEM && t.perApp()).map(Enum::name).toList();
    private static final String SYSTEM_ACCOUNTS = SYSTEM_ACCOUNTS_START
            + String.join(PLACEHOLDER_SEPARATOR, Collections.nCopies(PER_APP_SYSTEM_TYPES.size(), PLACEHOLDER))
            + SYSTEM_ACCOUNTS_END;

    private final JdbcTemplate jdbc;

    public ReadinessJdbcAdapter(DataSource dataSource, ReadinessSettings settings) {
        this.jdbc = new JdbcTemplate(dataSource);
        long seconds = Math.max(1L, (long) Math.ceil(settings.timeBudget().toMillis() / 1000.0));
        this.jdbc.setQueryTimeout((int) Math.min(Integer.MAX_VALUE, seconds));
    }

    @Override
    public Optional<WalletApp> findApp(String appCode) {
        return jdbc.query(APP_BY_CODE, (rs, n) -> new WalletApp(rs.getString("app_code"), rs.getString("display_name"),
                rs.getBoolean("enabled"), rs.getBoolean("can_issue"), rs.getBoolean("can_consume"),
                rs.getLong("version")), appCode).stream().findFirst();
    }

    @Override
    public boolean treasuryConfigured(String tenantId, String appCode) {
        Long count = jdbc.queryForObject(TREASURY_ROWS, Long.class, tenantId, appCode);
        return count != null && count > 0;
    }

    @Override
    public SystemAccounts systemAccounts(String tenantId, String appCode) {
        List<Object> args = new ArrayList<>(PER_APP_SYSTEM_TYPES.size() + 2);
        args.add(tenantId);
        args.add(appCode);
        args.addAll(PER_APP_SYSTEM_TYPES);
        return jdbc.queryForObject(SYSTEM_ACCOUNTS, (rs, n) -> new SystemAccounts(rs.getInt(COLUMN_PRESENT),
                rs.getInt(COLUMN_INACTIVE)), args.toArray());
    }
}
