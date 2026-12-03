package com.railcab.wallet.adapter.out.persistence.jdbc;

/** SQL of the account statements ({@link StatementJdbcAdapter}). */
final class StatementSql {

    private StatementSql() {
    }

    /** Signed movement of an entry relative to the account's normal side. */
    private static final String SIGNED = "CASE WHEN e.direction = :normal THEN e.amount ELSE -e.amount END";

    static final String APP_FILTER = " AND e.app_code = :app";

    static final String NET_BEFORE = "SELECT COALESCE(SUM(" + SIGNED + "), 0) FROM ledger_entry e "
            + "WHERE e.account_id = :account AND e.posted_at < :before";

    static final String RECORDED_BEFORE = "SELECT e.balance_after FROM ledger_entry e WHERE e.account_id = :account "
            + "AND e.posted_at < :before ORDER BY e.posted_at DESC, e.id DESC LIMIT 1";

    static final String FLOWS = "SELECT j.journal_type, e.direction, SUM(e.amount) AS amount, COUNT(*) AS cnt "
            + "FROM ledger_entry e JOIN journal j ON j.id = e.journal_id WHERE e.account_id = :account "
            + "AND e.posted_at >= :from AND e.posted_at < :to";
    static final String FLOWS_GROUP = " GROUP BY j.journal_type, e.direction";

    /** The running balance is the opening plus the signed entries up to and including the row, in posted_at, id order. */
    static final String LINES = "SELECT * FROM (SELECT e.id, e.journal_id, e.posted_at, e.direction, e.amount, "
            + "e.app_code, j.journal_type, j.description, j.reference_type, j.reference_id, j.reversal_of_journal_id, "
            + "j.status, j.correlation_id, CASE WHEN j.journal_type = 'FRANCHISE_COMMISSION' THEN j.metadata::text END "
            + "AS metadata, CAST(:opening AS NUMERIC) + SUM(" + SIGNED + ") OVER (ORDER BY e.posted_at, e.id ROWS BETWEEN "
            + "UNBOUNDED PRECEDING AND CURRENT ROW) AS running FROM ledger_entry e JOIN journal j ON j.id = e.journal_id "
            + "WHERE e.account_id = :account AND e.posted_at >= :from AND e.posted_at < :to";
    static final String LINES_TAIL = ") t ORDER BY t.posted_at, t.id LIMIT :limit OFFSET :offset";

    static final String ACTIVE_MONTHS = "SELECT to_char(e.posted_at AT TIME ZONE :zone, 'YYYY-MM') AS month, "
            + "COUNT(*) AS cnt FROM ledger_entry e WHERE e.account_id = :account GROUP BY 1 ORDER BY 1 DESC";

    static final String MONTH_FLOWS = "SELECT to_char(e.posted_at AT TIME ZONE :zone, 'YYYY-MM') AS month, e.direction, "
            + "SUM(e.amount) AS amount, COUNT(*) AS cnt FROM ledger_entry e WHERE e.account_id = :account "
            + "AND e.posted_at >= :from AND e.posted_at < :to";
    static final String MONTH_FLOWS_GROUP = " GROUP BY 1, e.direction";
}
