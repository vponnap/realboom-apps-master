package com.railcab.wallet.adapter.out.persistence.jdbc;

/** SQL of {@link ReadinessJdbcAdapter}: read-only, every organization-owned query filters on {@code tenant_id}. */
final class ReadinessSql {

    private ReadinessSql() {
    }

    static final String APP_BY_CODE = "SELECT app_code, display_name, enabled, can_issue, can_consume, version "
            + "FROM wallet_app WHERE app_code = ?";

    static final String TREASURY_ROWS = "SELECT COUNT(*) FROM wallet_treasury WHERE tenant_id = ? AND app_code = ?";

    /** Prefix of the system-account count; the account-type placeholders and {@link #SYSTEM_ACCOUNTS_END} follow. */
    static final String SYSTEM_ACCOUNTS_START = "SELECT COUNT(*) AS present, "
            + "COUNT(*) FILTER (WHERE status <> 'ACTIVE') AS inactive FROM ledger_account "
            + "WHERE tenant_id = ? AND owner_type = 'SYSTEM' AND app_code = ? AND account_type IN (";
    static final String SYSTEM_ACCOUNTS_END = ")";
    static final String PLACEHOLDER = "?";
    static final String PLACEHOLDER_SEPARATOR = ",";
    static final String COLUMN_PRESENT = "present";
    static final String COLUMN_INACTIVE = "inactive";
}
