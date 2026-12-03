package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.domain.model.AllocationStatus;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.LotAllocation;
import com.railcab.wallet.domain.port.LotRepository;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** PostgreSQL adapter of {@link LotRepository}. */
@Component
public class LotJpaAdapter implements LotRepository {

    private final CreditLotJpaRepository lots;
    private final LotAllocationJpaRepository allocations;
    private final Clock clock;
    private final EntityManager entityManager;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public LotJpaAdapter(CreditLotJpaRepository lots, LotAllocationJpaRepository allocations, Clock clock,
                         EntityManager entityManager, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.lots = lots;
        this.allocations = allocations;
        this.clock = clock;
        this.entityManager = entityManager;
    }

    @Override
    public void insertLot(CreditLot lot) {
        entityManager.persist(CreditLotEntity.from(lot, currency));
    }

    @Override
    public void updateLot(CreditLot lot) {
        lots.findById(lot.id()).orElseThrow(() -> new IllegalStateException("Lot " + lot.id() + " vanished"))
                .applyRemaining(lot.remainingAmount(), clock.instant());
    }

    @Override
    public List<CreditLot> openLotsOldestFirst(UUID customerAccountId, int page, int size) {
        return lots.findOpenOldestFirst(customerAccountId, PageRequest.of(page, size)).stream()
                .map(CreditLotEntity::toDomain).toList();
    }

    @Override
    public List<CreditLot> lotsBySourceJournal(UUID journalId) {
        return lots.findBySourceJournal(journalId).stream().map(CreditLotEntity::toDomain).toList();
    }

    @Override
    public Map<UUID, CreditLot> lotsByIds(Collection<UUID> ids) {
        return lots.findAllById(ids).stream().map(CreditLotEntity::toDomain)
                .collect(Collectors.toMap(CreditLot::id, Function.identity()));
    }

    @Override
    public void insertAllocation(LotAllocation allocation) {
        entityManager.persist(LotAllocationEntity.from(allocation, currency));
    }

    @Override
    public void updateAllocation(LotAllocation allocation) {
        allocations.findById(allocation.id())
                .orElseThrow(() -> new IllegalStateException("Allocation " + allocation.id() + " vanished"))
                .apply(allocation, clock.instant());
    }

    @Override
    public List<LotAllocation> allocationsByJournal(UUID journalId) {
        return allocations.findByJournal(journalId).stream().map(LotAllocationEntity::toDomain).toList();
    }

    @Override
    public List<LotAllocation> heldAllocations(UUID holdId) {
        return allocations.findByHoldAndStatus(holdId, AllocationStatus.HELD).stream()
                .map(LotAllocationEntity::toDomain).toList();
    }
}
