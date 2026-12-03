package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.EarningsPayout;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.PayoutStatus;
import com.railcab.wallet.domain.port.PayoutRepository;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** In-memory {@link PayoutRepository} with the same conditional status moves as the JDBC adapter. */
final class InMemoryPayouts implements PayoutRepository {

    final Map<UUID, EarningsPayout> rows = new LinkedHashMap<>();

    @Override
    public boolean insert(EarningsPayout payout) {
        if (findByKey(payout.tenantId(), payout.requestedBy(), payout.idempotencyKey()).isPresent()) {
            return false;
        }
        rows.put(payout.id(), payout);
        return true;
    }

    @Override
    public Optional<EarningsPayout> findById(UUID id) {
        return Optional.ofNullable(rows.get(id));
    }

    @Override
    public Optional<EarningsPayout> findByKey(String tenantId, String requestedBy, String idempotencyKey) {
        return rows.values().stream().filter(p -> p.tenantId().equals(tenantId) && p.requestedBy().equals(requestedBy)
                && p.idempotencyKey().equals(idempotencyKey)).findFirst();
    }

    @Override
    public Money reserved(String tenantId, OwnerType ownerType, String ownerId) {
        return rows.values().stream().filter(p -> p.tenantId().equals(tenantId) && p.ownerType() == ownerType && p.ownerId().equals(ownerId)
                        && (p.status() == PayoutStatus.PENDING_APPROVAL || (p.status() == PayoutStatus.APPROVED && p.payoutJournalId() == null)))
                .map(EarningsPayout::amount).reduce(Money.ZERO, Money::plus);
    }

    @Override
    public void setChangeRequest(UUID id, String changeRequestId, Instant at) {
        change(id, Set.of(PayoutStatus.values()), p -> copy(p, p.status(), changeRequestId, p.approvedBy(), p.payoutJournalId(),
                p.returnJournalId(), p.bankReference(), p.statusReason(), at));
    }

    @Override
    public void delete(UUID id) {
        rows.remove(id);
    }

    @Override
    public boolean claimApproval(UUID id, String approvedBy, Instant at) {
        return change(id, Set.of(PayoutStatus.PENDING_APPROVAL), p -> copy(p, PayoutStatus.APPROVED, p.changeRequestId(), approvedBy,
                null, null, null, null, at));
    }

    @Override
    public void setPayoutJournal(UUID id, UUID journalId, Instant at) {
        change(id, Set.of(PayoutStatus.APPROVED), p -> copy(p, p.status(), p.changeRequestId(), p.approvedBy(), journalId, null, null,
                null, at));
    }

    @Override
    public void revertApproval(UUID id, Instant at) {
        if (rows.get(id) != null && rows.get(id).payoutJournalId() == null) {
            change(id, Set.of(PayoutStatus.APPROVED), p -> copy(p, PayoutStatus.PENDING_APPROVAL, p.changeRequestId(), null, null, null,
                    null, null, at));
        }
    }

    @Override
    public boolean markPaid(UUID id, String bankReference, Instant at) {
        EarningsPayout p = rows.get(id);
        return p != null && p.payoutJournalId() != null && change(id, Set.of(PayoutStatus.APPROVED), r -> copy(r, PayoutStatus.PAID,
                r.changeRequestId(), r.approvedBy(), r.payoutJournalId(), null, bankReference, null, at));
    }

    @Override
    public boolean markReturned(UUID id, UUID returnJournalId, String reason, Instant at) {
        EarningsPayout p = rows.get(id);
        return p != null && p.payoutJournalId() != null && change(id, Set.of(PayoutStatus.APPROVED, PayoutStatus.PAID), r -> copy(r,
                PayoutStatus.RETURNED, r.changeRequestId(), r.approvedBy(), r.payoutJournalId(), returnJournalId, r.bankReference(), reason, at));
    }

    @Override
    public boolean reject(UUID id, String reason, Instant at) {
        return change(id, Set.of(PayoutStatus.PENDING_APPROVAL), p -> copy(p, PayoutStatus.REJECTED, p.changeRequestId(), null, null,
                null, null, reason, at));
    }

    @Override
    public Page page(String tenantId, OwnerType ownerType, String ownerId, PayoutStatus status, int page, int size) {
        List<EarningsPayout> all = rows.values().stream().filter(p -> p.tenantId().equals(tenantId)
                        && (ownerType == null || p.ownerType() == ownerType) && (ownerId == null || p.ownerId().equals(ownerId))
                        && (status == null || p.status() == status))
                .sorted(Comparator.comparing(EarningsPayout::createdAt).reversed()).toList();
        return new Page(all.stream().skip((long) page * size).limit(size).toList(), all.size());
    }

    private boolean change(UUID id, Set<PayoutStatus> from, UnaryOperator<EarningsPayout> how) {
        EarningsPayout p = rows.get(id);
        if (p == null || !from.contains(p.status())) {
            return false;
        }
        rows.put(id, how.apply(p));
        return true;
    }

    private static EarningsPayout copy(EarningsPayout p, PayoutStatus status, String changeRequestId, String approvedBy, UUID payoutJournal,
                                       UUID returnJournal, String bankReference, String reason, Instant at) {
        return new EarningsPayout(p.id(), p.tenantId(), p.ownerType(), p.ownerId(), p.appCode(), p.amount(), status, p.requestedBy(),
                p.idempotencyKey(), p.requestHash(), p.note(), changeRequestId, approvedBy, payoutJournal, returnJournal, bankReference,
                reason, p.createdAt(), at);
    }
}
