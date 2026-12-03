package com.railcab.wallet.adapter.out.persistence.jdbc;

/** SQL of the agent and franchise payouts ({@code earnings_payout}, V20). Every statement filters on the organization or the id. */
final class PayoutSql {

    private PayoutSql() {
    }

    static final String COLUMNS = "id, tenant_id, owner_type, owner_id, app_code, amount, status, requested_by, idempotency_key, "
            + "request_hash, note, change_request_id, approved_by, payout_journal_id, return_journal_id, bank_reference, status_reason, "
            + "created_at, updated_at";

    /** Parameters: the 19 columns, then the amount currency. A second payout by the same requester and key is dropped. */
    static final String INSERT = "INSERT INTO earnings_payout (" + COLUMNS + ", amount_currency) "
            + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT (tenant_id, requested_by, idempotency_key) DO NOTHING";
    static final String BY_ID = "SELECT " + COLUMNS + " FROM earnings_payout WHERE id = ?";
    static final String BY_KEY = "SELECT " + COLUMNS + " FROM earnings_payout WHERE tenant_id = ? AND requested_by = ? "
            + "AND idempotency_key = ?";
    /** Parameters: tenant, owner type, owner id. */
    static final String RESERVED = "SELECT COALESCE(SUM(amount), 0) FROM earnings_payout WHERE tenant_id = ? AND owner_type = ? "
            + "AND owner_id = ? AND (status = 'PENDING_APPROVAL' OR (status = 'APPROVED' AND payout_journal_id IS NULL))";
    static final String SET_CHANGE_REQUEST = "UPDATE earnings_payout SET change_request_id = ?, updated_at = ? WHERE id = ?";
    static final String DELETE = "DELETE FROM earnings_payout WHERE id = ? AND status = 'PENDING_APPROVAL' AND payout_journal_id IS NULL";
    static final String CLAIM_APPROVAL = "UPDATE earnings_payout SET status = 'APPROVED', approved_by = ?, updated_at = ? "
            + "WHERE id = ? AND status = 'PENDING_APPROVAL'";
    static final String SET_PAYOUT_JOURNAL = "UPDATE earnings_payout SET payout_journal_id = ?, updated_at = ? WHERE id = ? "
            + "AND status = 'APPROVED'";
    static final String REVERT_APPROVAL = "UPDATE earnings_payout SET status = 'PENDING_APPROVAL', approved_by = NULL, updated_at = ? "
            + "WHERE id = ? AND status = 'APPROVED' AND payout_journal_id IS NULL";
    static final String MARK_PAID = "UPDATE earnings_payout SET status = 'PAID', bank_reference = ?, updated_at = ? WHERE id = ? "
            + "AND status = 'APPROVED' AND payout_journal_id IS NOT NULL";
    static final String MARK_RETURNED = "UPDATE earnings_payout SET status = 'RETURNED', return_journal_id = ?, status_reason = ?, "
            + "updated_at = ? WHERE id = ? AND status IN ('APPROVED', 'PAID') AND payout_journal_id IS NOT NULL";
    static final String REJECT = "UPDATE earnings_payout SET status = 'REJECTED', status_reason = ?, updated_at = ? WHERE id = ? "
            + "AND status = 'PENDING_APPROVAL'";
    /** Filter of a page; each optional condition is appended with its parameter. */
    static final String PAGE_WHERE = " FROM earnings_payout WHERE tenant_id = ?";
    static final String AND_OWNER_TYPE = " AND owner_type = ?";
    static final String AND_OWNER_ID = " AND owner_id = ?";
    static final String AND_STATUS = " AND status = ?";
    static final String ORDER_PAGE = " ORDER BY created_at DESC, id LIMIT ? OFFSET ?";
}
