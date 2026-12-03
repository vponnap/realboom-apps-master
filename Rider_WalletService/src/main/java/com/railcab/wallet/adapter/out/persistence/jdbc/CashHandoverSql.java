package com.railcab.wallet.adapter.out.persistence.jdbc;

/** SQL of {@code cash_handover}. */
final class CashHandoverSql {

    static final String COLUMNS = "id, tenant_id, collector_user_id, amount, note, status, request_key, requested_at, "
            + "decided_by, decided_at, decision_note, app_code, journal_id";

    static final String INSERT = "INSERT INTO cash_handover (" + COLUMNS + ", amount_currency) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
            + "ON CONFLICT (tenant_id, collector_user_id, request_key) DO NOTHING";

    static final String BY_KEY = "SELECT " + COLUMNS + " FROM cash_handover WHERE tenant_id = ? AND collector_user_id = ? AND request_key = ?";

    static final String BY_ID = "SELECT " + COLUMNS + " FROM cash_handover WHERE tenant_id = ? AND id = ?";

    static final String BY_COLLECTOR = "SELECT " + COLUMNS + " FROM cash_handover WHERE tenant_id = ? AND collector_user_id = ? "
            + "ORDER BY requested_at DESC LIMIT ?";

    static final String BY_STATUS = "SELECT " + COLUMNS + " FROM cash_handover WHERE tenant_id = ? AND status = ? "
            + "ORDER BY requested_at DESC LIMIT ?";

    static final String PENDING_TOTAL = "SELECT COALESCE(SUM(amount), 0) FROM cash_handover "
            + "WHERE tenant_id = ? AND collector_user_id = ? AND status = 'PENDING'";

    static final String DECIDE = "UPDATE cash_handover SET status = ?, decided_by = ?, decided_at = ?, decision_note = ?, "
            + "app_code = ?, journal_id = ? WHERE id = ? AND status = 'PENDING'";

    private CashHandoverSql() {
    }
}
