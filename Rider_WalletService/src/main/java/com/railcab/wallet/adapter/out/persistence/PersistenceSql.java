package com.railcab.wallet.adapter.out.persistence;

/** SQL used by the persistence adapters where plain JDBC beats JPA (upserts, aggregates, dynamic filters). */
public final class PersistenceSql {

    private PersistenceSql() {
    }

    // ---- sale settlement (V19) ----
    /** The settlement status of one journal (null for journals other than SALE). Parameter: journal id. */
    public static final String SETTLEMENT_STATUS = "SELECT settlement_status FROM journal WHERE id = ?";
    /** Records the settlement status of a journal just posted. Parameters: status, settled_at (nullable), journal id. */
    public static final String SETTLEMENT_SET = "UPDATE journal SET settlement_status = ?, settled_at = ? WHERE id = ?";
    /** Moves the settlement status only from the expected one. Parameters: new status, settled_at, journal id, expected status. */
    public static final String SETTLEMENT_MOVE = "UPDATE journal SET settlement_status = ?, settled_at = ? WHERE id = ? "
            + "AND settlement_status = ?";
    /**
     * POSTED sales still PENDING posted before a moment, per organization and app, oldest first (idx_journal_pending_settlement).
     * Parameters: cutoff, limit.
     */
    public static final String PENDING_SALES_BEFORE = "SELECT tenant_id, app_code, COUNT(*) AS n, SUM(total_amount) AS total, "
            + "MIN(posted_at) AS oldest FROM journal WHERE settlement_status = 'PENDING' AND journal_type = 'SALE' "
            + "AND status = 'POSTED' AND posted_at < ? GROUP BY tenant_id, app_code ORDER BY MIN(posted_at) LIMIT ?";

    /**
     * POSTED CASH sales still PENDING, oldest first, with what each booked to its provider's DRIVER_DUES (the company's money the
     * provider's earnings did not cover). The provider is the journal's subject. Parameter: limit.
     */
    public static final String PENDING_CASH_SALES = "SELECT j.tenant_id, j.id, j.reference_id, j.subject_user_id, j.posted_at, "
            + "COALESCE((SELECT SUM(e.amount) FROM ledger_entry e JOIN ledger_account a ON a.id = e.account_id "
            + "WHERE e.journal_id = j.id AND a.account_type = 'DRIVER_DUES' AND e.direction = 'DEBIT'), 0) AS dues "
            + "FROM journal j WHERE j.settlement_status = 'PENDING' AND j.journal_type = 'SALE' AND j.status = 'POSTED' "
            + "AND j.metadata->>'source' = 'CASH' ORDER BY j.posted_at, j.id LIMIT ?";

    // ---- accounts ----
    /** Sets a transaction-local setting (third argument true = until the transaction ends); one text parameter. */
    public static final String SET_LOCAL_SETTING = "SELECT set_config(?, ?, true)";

    /**
     * Offline sales cash one agent still holds for one application: the debits of SYS_OFFLINE_SALES[app] by their POSTED offline
     * SALE journals less the credits by their POSTED handovers. The agent is the journal's collectorUserId (both journal types
     * keep it); a reversed journal no longer counts. Parameters: tenant, app, collector.
     */
    public static final String OFFLINE_HELD_BY = "SELECT COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE -e.amount END), 0)"
            + " FROM ledger_entry e JOIN ledger_account a ON a.id = e.account_id JOIN journal j ON j.id = e.journal_id "
            + "WHERE a.tenant_id = ? AND a.owner_type = 'SYSTEM' AND a.account_type = 'SYS_OFFLINE_SALES' AND j.status = 'POSTED' "
            + "AND j.journal_type IN ('SALE', 'SALE_REFUND', 'OFFLINE_SALE_HANDOVER') AND a.app_code = ? AND j.metadata->>'collectorUserId' = ?";

    public static final String ACCOUNT_ID_BY_KEY = "SELECT id FROM ledger_account WHERE tenant_id = ? AND owner_type = ? "
            + "AND owner_id = ? AND account_type = ? AND COALESCE(app_code, '') = ?";
    /** Ids, among a {@code uuid[]} array literal, of the accounts with one owner type (no row is locked). */
    public static final String ACCOUNT_IDS_OF_OWNER_TYPE = "SELECT id FROM ledger_account WHERE owner_type = ? "
            + "AND id = ANY (CAST(? AS uuid[]))";
    public static final String ACCOUNT_INSERT_IF_ABSENT = "INSERT INTO ledger_account (id, account_no, owner_type, "
            + "owner_id, account_type, app_code, tenant_id, normal_side, balance, credit_limit, status, version, "
            + "created_at, updated_at, balance_currency, credit_limit_currency) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 'ACTIVE', 0, ?, ?, ?, ?) ON CONFLICT DO NOTHING";

    // ---- per-app summary ----
    public static final String SUMMARY_UPSERT = "INSERT INTO app_ledger_summary (account_id, app_code, total_credit, "
            + "total_debit, last_entry_at, version, total_credit_currency, total_debit_currency) VALUES (?, ?, ?, ?, ?, 0, ?, ?) "
            + "ON CONFLICT (account_id, app_code) DO "
            + "UPDATE SET total_credit = app_ledger_summary.total_credit + EXCLUDED.total_credit, "
            + "total_debit = app_ledger_summary.total_debit + EXCLUDED.total_debit, "
            + "last_entry_at = GREATEST(app_ledger_summary.last_entry_at, EXCLUDED.last_entry_at), "
            + "version = app_ledger_summary.version + 1";

    // ---- agent links ----
    public static final String LINK_COLUMNS = "id, tenant_id, customer_user_id, agent_user_id, app_code, source, status, "
            + "linked_at, ended_at, ended_by";
    public static final String LINK_ACTIVE = "SELECT " + LINK_COLUMNS + " FROM agent_customer_link WHERE tenant_id = ? "
            + "AND customer_user_id = ? AND status = 'ACTIVE'";
    public static final String LINK_BY_ID = "SELECT " + LINK_COLUMNS + " FROM agent_customer_link WHERE id = ?";
    public static final String LINK_INSERT_IF_NO_ACTIVE = "INSERT INTO agent_customer_link (" + LINK_COLUMNS + ") "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (tenant_id, customer_user_id) WHERE status = 'ACTIVE' "
            + "DO NOTHING";
    public static final String LINK_UPDATE = "UPDATE agent_customer_link SET status = ?, ended_at = ?, ended_by = ? "
            + "WHERE id = ?";

    // ---- outbox ----
    public static final String OUTBOX_INSERT = "INSERT INTO wallet_outbox (id, event_type, aggregate_id, message_key, "
            + "payload, status, attempts, created_at) VALUES (?, ?, ?, ?, ?::jsonb, 'PENDING', 0, ?)";
    public static final String OUTBOX_PENDING = "SELECT id, event_type, aggregate_id, message_key, payload::text AS "
            + "payload, attempts, created_at FROM wallet_outbox WHERE status = 'PENDING' ORDER BY created_at, id LIMIT ?";
    public static final String OUTBOX_SENT = "UPDATE wallet_outbox SET status = 'SENT', sent_at = ? WHERE id = ?";
    public static final String OUTBOX_FAILED = "UPDATE wallet_outbox SET status = ?, attempts = ?, last_error = ? "
            + "WHERE id = ?";

    // ---- reconciliation ----
    public static final String RECON_INSERT = "INSERT INTO reconciliation_run (id, started_at, finished_at, status, "
            + "accounts_checked, mismatch_count, mismatches) VALUES (?, ?, ?, ?, ?, ?, ?::jsonb)";
    public static final String RECON_UPDATE = "UPDATE reconciliation_run SET finished_at = ?, status = ?, "
            + "accounts_checked = ?, mismatch_count = ?, mismatches = ?::jsonb WHERE id = ?";
    public static final String RECON_COUNT_ACCOUNTS = "SELECT COUNT(*) FROM ledger_account";
    public static final String RECON_ACCOUNT_BALANCES = "SELECT a.account_no, a.balance, "
            + "COALESCE(SUM(CASE WHEN e.direction = a.normal_side THEN e.amount ELSE -e.amount END), 0) AS computed "
            + "FROM ledger_account a LEFT JOIN ledger_entry e ON e.account_id = a.id "
            + "GROUP BY a.id, a.account_no, a.balance "
            + "HAVING a.balance <> COALESCE(SUM(CASE WHEN e.direction = a.normal_side THEN e.amount ELSE -e.amount END), 0)";
    public static final String RECON_JOURNALS = "SELECT j.id, j.total_amount, COUNT(e.id) AS lines, "
            + "COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE 0 END), 0) AS debits, "
            + "COALESCE(SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE 0 END), 0) AS credits "
            + "FROM journal j LEFT JOIN ledger_entry e ON e.journal_id = j.id GROUP BY j.id, j.total_amount "
            + "HAVING COUNT(e.id) < 2 "
            + "OR COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE 0 END), 0) "
            + "<> COALESCE(SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE 0 END), 0) "
            + "OR COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE 0 END), 0) <> j.total_amount";
    public static final String RECON_GLOBAL = "SELECT "
            + "COALESCE(SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE 0 END), 0) AS debits, "
            + "COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE 0 END), 0) AS credits FROM ledger_entry";
    public static final String RECON_LOTS = "SELECT a.account_no, a.balance, COALESCE(l.remaining, 0) AS remaining "
            + "FROM ledger_account a LEFT JOIN (SELECT customer_account_id, SUM(remaining_amount) AS remaining "
            + "FROM credit_lot GROUP BY customer_account_id) l ON l.customer_account_id = a.id "
            + "WHERE a.account_type = 'CUSTOMER_WALLET' AND a.balance <> COALESCE(l.remaining, 0)";
    public static final String RECON_HELD = "SELECT a.account_no, a.balance, COALESCE(h.held, 0) AS held "
            + "FROM ledger_account a LEFT JOIN (SELECT w.tenant_id, w.owner_id, SUM(la.amount) AS held "
            + "FROM lot_allocation la JOIN credit_lot cl ON cl.id = la.lot_id "
            + "JOIN ledger_account w ON w.id = cl.customer_account_id WHERE la.status = 'HELD' "
            + "GROUP BY w.tenant_id, w.owner_id) h ON h.tenant_id = a.tenant_id AND h.owner_id = a.owner_id "
            + "WHERE a.account_type = 'CUSTOMER_HELD' AND a.balance <> COALESCE(h.held, 0)";
    /**
     * Pending accounts (V19) whose balance differs from what the sales still PENDING parked in them: a settlement or a cancellation
     * always takes out exactly what its sale put in, so anything else is a mismatch.
     */
    public static final String RECON_PENDING = "SELECT a.account_no, a.balance, COALESCE(p.parked, 0) AS parked "
            + "FROM ledger_account a LEFT JOIN (SELECT e.account_id, SUM(e.amount) AS parked FROM ledger_entry e "
            + "JOIN journal j ON j.id = e.journal_id WHERE j.journal_type = 'SALE' AND j.settlement_status = 'PENDING' "
            + "AND j.status = 'POSTED' AND e.direction = 'CREDIT' GROUP BY e.account_id) p ON p.account_id = a.id "
            + "WHERE a.account_type IN ('CUSTOMER_WALLET_PENDING', 'AGENT_EARNINGS_PENDING', 'FRANCHISE_EARNINGS_PENDING', "
            + "'DRIVER_EARNINGS_PENDING') AND a.balance <> COALESCE(p.parked, 0)";
}
