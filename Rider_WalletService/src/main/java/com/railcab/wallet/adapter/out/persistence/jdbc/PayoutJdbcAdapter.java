package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.adapter.out.persistence.AmountCurrency;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.domain.model.EarningsPayout;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.PayoutStatus;
import com.railcab.wallet.domain.port.PayoutRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL adapter of {@link PayoutRepository} ({@code earnings_payout}, V20). */
@Component
public class PayoutJdbcAdapter implements PayoutRepository {

    private static final RowMapper<EarningsPayout> ROW = (rs, n) -> new EarningsPayout(JdbcValues.uuid(rs, "id"),
            rs.getString("tenant_id"), OwnerType.valueOf(rs.getString("owner_type")), rs.getString("owner_id"), rs.getString("app_code"),
            Money.of(rs.getBigDecimal("amount")), PayoutStatus.valueOf(rs.getString("status")), rs.getString("requested_by"),
            rs.getString("idempotency_key"), rs.getString("request_hash"), rs.getString("note"), rs.getString("change_request_id"),
            rs.getString("approved_by"), JdbcValues.uuid(rs, "payout_journal_id"), JdbcValues.uuid(rs, "return_journal_id"),
            rs.getString("bank_reference"), rs.getString("status_reason"), JdbcValues.instant(rs, "created_at"),
            JdbcValues.instant(rs, "updated_at"));

    private final JdbcTemplate jdbc;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public PayoutJdbcAdapter(JdbcTemplate jdbc, WalletMoneyProperties money) {
        this.jdbc = jdbc;
        this.currency = money.currency();
    }

    @Override
    public boolean insert(EarningsPayout p) {
        return jdbc.update(PayoutSql.INSERT, p.id(), p.tenantId(), p.ownerType().name(), p.ownerId(), p.appCode(), p.amount().value(),
                p.status().name(), p.requestedBy(), p.idempotencyKey(), p.requestHash(), p.note(), p.changeRequestId(), p.approvedBy(),
                p.payoutJournalId(), p.returnJournalId(), p.bankReference(), p.statusReason(), JdbcValues.ts(p.createdAt()),
                JdbcValues.ts(p.updatedAt()), AmountCurrency.of(p.amount(), currency)) == 1;
    }

    @Override
    public Optional<EarningsPayout> findById(UUID id) {
        return jdbc.query(PayoutSql.BY_ID, ROW, id).stream().findFirst();
    }

    @Override
    public Optional<EarningsPayout> findByKey(String tenantId, String requestedBy, String idempotencyKey) {
        return jdbc.query(PayoutSql.BY_KEY, ROW, tenantId, requestedBy, idempotencyKey).stream().findFirst();
    }

    @Override
    public Money reserved(String tenantId, OwnerType ownerType, String ownerId) {
        BigDecimal sum = jdbc.queryForObject(PayoutSql.RESERVED, BigDecimal.class, tenantId, ownerType.name(), ownerId);
        return Money.of(sum == null ? BigDecimal.ZERO : sum);
    }

    @Override
    public void setChangeRequest(UUID id, String changeRequestId, Instant at) {
        jdbc.update(PayoutSql.SET_CHANGE_REQUEST, changeRequestId, JdbcValues.ts(at), id);
    }

    @Override
    public void delete(UUID id) {
        jdbc.update(PayoutSql.DELETE, id);
    }

    @Override
    public boolean claimApproval(UUID id, String approvedBy, Instant at) {
        return jdbc.update(PayoutSql.CLAIM_APPROVAL, approvedBy, JdbcValues.ts(at), id) == 1;
    }

    @Override
    public void setPayoutJournal(UUID id, UUID journalId, Instant at) {
        jdbc.update(PayoutSql.SET_PAYOUT_JOURNAL, journalId, JdbcValues.ts(at), id);
    }

    @Override
    public void revertApproval(UUID id, Instant at) {
        jdbc.update(PayoutSql.REVERT_APPROVAL, JdbcValues.ts(at), id);
    }

    @Override
    public boolean markPaid(UUID id, String bankReference, Instant at) {
        return jdbc.update(PayoutSql.MARK_PAID, bankReference, JdbcValues.ts(at), id) == 1;
    }

    @Override
    public boolean markReturned(UUID id, UUID returnJournalId, String reason, Instant at) {
        return jdbc.update(PayoutSql.MARK_RETURNED, returnJournalId, reason, JdbcValues.ts(at), id) == 1;
    }

    @Override
    public boolean reject(UUID id, String reason, Instant at) {
        return jdbc.update(PayoutSql.REJECT, reason, JdbcValues.ts(at), id) == 1;
    }

    @Override
    public Page page(String tenantId, OwnerType ownerType, String ownerId, PayoutStatus status, int page, int size) {
        StringBuilder where = new StringBuilder(PayoutSql.PAGE_WHERE);
        List<Object> args = new ArrayList<>(List.of(tenantId));
        if (ownerType != null) {
            where.append(PayoutSql.AND_OWNER_TYPE);
            args.add(ownerType.name());
        }
        if (ownerId != null) {
            where.append(PayoutSql.AND_OWNER_ID);
            args.add(ownerId);
        }
        if (status != null) {
            where.append(PayoutSql.AND_STATUS);
            args.add(status.name());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        List<EarningsPayout> rows = jdbc.query("SELECT " + PayoutSql.COLUMNS + where + PayoutSql.ORDER_PAGE, ROW, pageArgs.toArray());
        return new Page(rows, total == null ? 0 : total);
    }
}
