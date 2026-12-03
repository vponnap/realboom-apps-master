package com.railcab.wallet.adapter.out.persistence.jdbc;

/** SQL of the read model ({@link WalletReadJdbcAdapter}); filters are appended as {@code AND ...} clauses. */
final class ReadSql {

    private ReadSql() {
    }

    static final String PER_APP = "SELECT app_code, total_credit, total_debit, last_entry_at FROM app_ledger_summary "
            + "WHERE account_id = :id ORDER BY app_code";

    static final String ENTRY_FROM = " FROM ledger_entry e JOIN journal j ON j.id = e.journal_id "
            + "JOIN ledger_account a ON a.id = e.account_id WHERE e.account_id = :account";
    static final String ENTRY_SELECT = "SELECT e.id, e.journal_id, j.journal_type, e.direction, e.amount, e.app_code, "
            + "e.balance_after, e.posted_at, j.description, j.reference_type, j.reference_id, j.status, "
            + "COALESCE((SELECT a2.owner_id FROM ledger_entry e2 JOIN ledger_account a2 ON a2.id = e2.account_id "
            + "WHERE e2.journal_id = e.journal_id AND a2.owner_type <> 'SYSTEM' AND a2.owner_id <> a.owner_id LIMIT 1), "
            + "j.metadata->>'customerUserId') AS counterparty";
    static final String ENTRY_ORDER = " ORDER BY e.posted_at DESC, e.id DESC LIMIT :limit OFFSET :offset";

    static final String JOURNAL_LINES = "SELECT e.account_id, a.account_no, a.account_type, a.owner_type, a.owner_id, "
            + "e.direction, e.amount, e.app_code, e.balance_after FROM ledger_entry e "
            + "JOIN ledger_account a ON a.id = e.account_id WHERE e.journal_id = :id ORDER BY e.direction DESC, a.account_no";
    static final String LOTS_CREATED = "SELECT id, source_app_code, source_type, source_agent_id, original_amount, "
            + "remaining_amount, created_at FROM credit_lot WHERE source_journal_id = :id ORDER BY seq";
    static final String ALLOCATIONS = "SELECT la.lot_id, cl.source_app_code, cl.source_agent_id, la.amount, "
            + "la.consuming_app_code FROM lot_allocation la JOIN credit_lot cl ON cl.id = la.lot_id "
            + "WHERE la.consume_journal_id = :id AND la.status <> 'RELEASED' ORDER BY la.seq";

    static final String JOURNAL_COLUMNS = "SELECT j.id, j.tenant_id, j.journal_type, j.idempotency_scope, "
            + "j.idempotency_key, j.request_hash, j.app_code, j.initiated_by_user_id, j.initiated_by_role, "
            + "j.subject_user_id, j.reference_type, j.reference_id, j.status, j.reversal_of_journal_id, "
            + "j.related_journal_id, j.correlation_id, j.description, j.total_amount, j.posted_at";
    static final String JOURNAL_FROM = " FROM journal j WHERE (CAST(:tenant AS text) IS NULL OR j.tenant_id = :tenant)";
    static final String JOURNAL_PARTY = " AND EXISTS (SELECT 1 FROM ledger_entry pe JOIN ledger_account pa "
            + "ON pa.id = pe.account_id WHERE pe.journal_id = j.id AND pa.owner_type = '%s' AND pa.owner_id = :%s)";
    static final String JOURNAL_ORDER = " ORDER BY j.posted_at DESC, j.id DESC LIMIT :limit OFFSET :offset";

    static final String ACCOUNT_COLUMNS = "SELECT id, account_no, owner_type, owner_id, account_type, app_code, "
            + "normal_side, balance, credit_limit, status, created_at, updated_at";
    static final String ACCOUNT_FROM = " FROM ledger_account WHERE (CAST(:tenant AS text) IS NULL OR tenant_id = :tenant)";
    static final String ACCOUNT_ORDER = " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset";
    static final String ACCOUNTS_OF_OWNER = ACCOUNT_COLUMNS + ACCOUNT_FROM
            + " AND owner_id = :owner AND owner_type <> 'SYSTEM' ORDER BY account_type";

    static final String AGENT_CUSTOMERS_FROM = " FROM agent_customer_link l WHERE l.tenant_id = :tenant "
            + "AND l.agent_user_id = :agent AND l.status = 'ACTIVE'";
    static final String AGENT_CUSTOMERS = "SELECT l.id, l.customer_user_id, l.app_code, l.source, l.linked_at, "
            + "(SELECT COALESCE(SUM(j.total_amount), 0) FROM journal j WHERE j.tenant_id = l.tenant_id "
            + "AND j.journal_type = 'AGENT_LOAD' AND j.status = 'POSTED' AND j.initiated_by_user_id = l.agent_user_id "
            + "AND j.subject_user_id = l.customer_user_id) AS loaded, "
            + "(SELECT COALESCE(SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE -e.amount END), 0) "
            + "FROM journal j JOIN ledger_entry e ON e.journal_id = j.id JOIN ledger_account ra ON ra.id = e.account_id "
            + "WHERE j.tenant_id = l.tenant_id AND j.subject_user_id = l.customer_user_id AND j.status = 'POSTED' "
            + "AND j.journal_type IN ('CONSUME', 'HOLD_CAPTURE', 'REFUND') AND ra.account_type = 'SYS_APP_REVENUE') "
            + "AS consumed, "
            + "(SELECT COALESCE(SUM(j.total_amount), 0) FROM journal j WHERE j.tenant_id = l.tenant_id "
            + "AND j.journal_type = 'AGENT_COMMISSION' AND j.status = 'POSTED' AND j.subject_user_id = l.agent_user_id "
            + "AND j.metadata->>'customerUserId' = l.customer_user_id) AS commission, "
            + "COALESCE((SELECT w.balance FROM ledger_account w WHERE w.tenant_id = l.tenant_id "
            + "AND w.owner_type = 'CUSTOMER' AND w.owner_id = l.customer_user_id AND w.account_type = 'CUSTOMER_WALLET'), 0) "
            + "AS balance" + AGENT_CUSTOMERS_FROM + " ORDER BY l.linked_at DESC, l.id DESC LIMIT :limit OFFSET :offset";

    static final String LINK_FROM = " FROM agent_customer_link WHERE tenant_id = :tenant";
    static final String LINK_ORDER = " ORDER BY linked_at DESC, id DESC LIMIT :limit OFFSET :offset";

    static final String SYSTEM_TOTALS = "SELECT a.app_code, a.account_type, j.journal_type, e.direction, "
            + "SUM(e.amount) AS amount FROM ledger_entry e JOIN ledger_account a ON a.id = e.account_id "
            + "JOIN journal j ON j.id = e.journal_id WHERE (CAST(:tenant AS text) IS NULL OR a.tenant_id = :tenant) AND a.owner_type = 'SYSTEM' "
            + "AND a.app_code IS NOT NULL";
    static final String SYSTEM_TOTALS_GROUP = " GROUP BY a.app_code, a.account_type, j.journal_type, e.direction";

    static final String SETTLEMENT = "SELECT cl.source_app_code, la.consuming_app_code, "
            + "SUM(la.amount - la.refunded_amount) AS amount FROM lot_allocation la "
            + "JOIN credit_lot cl ON cl.id = la.lot_id JOIN journal j ON j.id = la.consume_journal_id "
            + "JOIN ledger_account w ON w.id = cl.customer_account_id WHERE (CAST(:tenant AS text) IS NULL OR w.tenant_id = :tenant) "
            + "AND la.status = 'ALLOCATED' AND j.journal_type IN ('CONSUME', 'HOLD_CAPTURE')";
    static final String SETTLEMENT_GROUP = " GROUP BY cl.source_app_code, la.consuming_app_code "
            + "HAVING SUM(la.amount - la.refunded_amount) > 0 ORDER BY cl.source_app_code, la.consuming_app_code";

    static final String WALLET_BALANCES = "SELECT owner_id, balance FROM ledger_account WHERE tenant_id = :tenant "
            + "AND account_type = 'CUSTOMER_WALLET' AND owner_id IN (:ids)";

    static final String USER_FLOWS = "SELECT a.owner_id, j.journal_type, e.direction, SUM(e.amount) AS amount "
            + "FROM ledger_entry e JOIN ledger_account a ON a.id = e.account_id JOIN journal j ON j.id = e.journal_id "
            + "WHERE a.tenant_id = :tenant AND a.account_type = 'CUSTOMER_WALLET' AND a.owner_id IN (:ids) "
            + "AND j.status = 'POSTED' AND j.journal_type IN ('ADMIN_GRANT', 'AGENT_LOAD', 'PURCHASE', 'MEMBER_TRANSFER', "
            + "'CONSUME', 'REFUND')";
    static final String USER_FLOWS_GROUP = " GROUP BY a.owner_id, j.journal_type, e.direction";

    /** The SALE journals of some event ids (reference_id) in an organization, with the shares from their metadata. */
    /** Users whose spendable wallet still holds unspent wallet-ride earnings, for the one-time move to the payout balance. */
    static final String USERS_WITH_RIDE_EARNINGS = "SELECT DISTINCT a.owner_id FROM credit_lot cl JOIN ledger_account a ON a.id = cl.customer_account_id "
            + "WHERE a.tenant_id = :tenant AND a.account_type = 'CUSTOMER_WALLET' AND cl.source_type = 'RIDE_EARNING' "
            + "AND cl.remaining_amount > 0 ORDER BY a.owner_id LIMIT :limit";

    // keyset page of the above: owner ids after :after ("" = from the start)
    static final String USERS_WITH_RIDE_EARNINGS_AFTER = "SELECT DISTINCT a.owner_id FROM credit_lot cl JOIN ledger_account a ON a.id = cl.customer_account_id "
            + "WHERE a.tenant_id = :tenant AND a.account_type = 'CUSTOMER_WALLET' AND cl.source_type = 'RIDE_EARNING' "
            + "AND cl.remaining_amount > 0 AND a.owner_id > :after ORDER BY a.owner_id LIMIT :limit";

    static final String TENANTS_WITH_RIDE_EARNINGS = "SELECT DISTINCT a.tenant_id FROM credit_lot cl JOIN ledger_account a ON a.id = cl.customer_account_id "
            + "WHERE a.account_type = 'CUSTOMER_WALLET' AND cl.source_type = 'RIDE_EARNING' AND cl.remaining_amount > 0 "
            + "ORDER BY a.tenant_id LIMIT :limit";

    // the gross is the metadata's: a CASH sale's journal total leaves out the share the provider kept
    static final String SALES_BY_EVENT = "SELECT reference_id, reference_type, status, metadata->>'gross' AS gross, (metadata->'shares')::text AS shares "
            + "FROM journal WHERE tenant_id = :tenant AND journal_type = 'SALE' AND reference_id IN (:events)";

    /** The SALE journals posted in [:from, :to), oldest first and stable on id; one page (:limit, :offset). */
    static final String SALES_POSTED_BETWEEN = "SELECT reference_id, reference_type, status, metadata->>'gross' AS gross, "
            + "(metadata->'shares')::text AS shares FROM journal WHERE tenant_id = :tenant AND journal_type = 'SALE' "
            + "AND posted_at >= :from AND posted_at < :to ORDER BY posted_at, id LIMIT :limit OFFSET :offset";

    /**
     * Offline sales cash per agent and application: what each agent's POSTED offline SALE journals put into SYS_OFFLINE_SALES[app]
     * (collected) and what their POSTED handovers took out (handed over). The agent is the journal's collectorUserId.
     * Optional filters :app and :heldOnly; most held first.
     */
    static final String OFFLINE_HOLDINGS_BASE = "SELECT j.metadata->>'collectorUserId' AS collector, a.app_code, "
            + "COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount END), 0) AS collected, "
            + "COALESCE(SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount END), 0) AS handed_over, MAX(e.posted_at) AS last_at "
            + "FROM ledger_entry e JOIN ledger_account a ON a.id = e.account_id JOIN journal j ON j.id = e.journal_id "
            + "WHERE a.tenant_id = :tenant AND a.owner_type = 'SYSTEM' AND a.account_type = 'SYS_OFFLINE_SALES' "
            + "AND j.status = 'POSTED' AND j.journal_type IN ('SALE', 'OFFLINE_SALE_HANDOVER') "
            + "AND COALESCE(j.metadata->>'collectorUserId', '') <> '' "
            + "AND (CAST(:app AS varchar) IS NULL OR a.app_code = CAST(:app AS varchar)) "
            + "GROUP BY j.metadata->>'collectorUserId', a.app_code "
            + "HAVING (:heldOnly = false OR COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE -e.amount END), 0) <> 0)";
    static final String OFFLINE_HOLDINGS = OFFLINE_HOLDINGS_BASE
            + " ORDER BY (COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE -e.amount END), 0)) DESC, collector, a.app_code "
            + "LIMIT :limit OFFSET :offset";
    static final String OFFLINE_HOLDINGS_COUNT = "SELECT COUNT(*) FROM (" + OFFLINE_HOLDINGS_BASE + ") holdings";

    static final String PARTY_TOTALS = "SELECT account_type, COALESCE(SUM(balance), 0) AS total, COUNT(*) AS n "
            + "FROM ledger_account WHERE (CAST(:tenant AS text) IS NULL OR tenant_id = :tenant) AND owner_type <> 'SYSTEM' GROUP BY account_type";

    static final String RUN_COLUMNS = "SELECT id, started_at, finished_at, status, accounts_checked, "
            + "mismatches::text AS mismatches FROM reconciliation_run";
    static final String RUN_ORDER = " ORDER BY started_at DESC, id DESC LIMIT :limit OFFSET :offset";
    static final String RUN_COUNT = "SELECT COUNT(*) FROM reconciliation_run";

    static final String COUNT = "SELECT COUNT(*)";
}
