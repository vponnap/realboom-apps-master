package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.LotAllocation;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Credit lots and their allocations. Every change happens while the owning CUSTOMER_WALLET account is locked, so
 * lots need no locks of their own.
 */
public interface LotRepository {

    void insertLot(CreditLot lot);

    void updateLot(CreditLot lot);

    /**
     * One page of the lots of a wallet with credits left, oldest first (created time, then insertion order). The
     * caller holds the wallet's lock, so the open lots cannot change between pages.
     *
     * @param customerAccountId wallet account
     * @param page              zero-based page
     * @param size              lots per page
     * @return the page, oldest first; shorter than {@code size} on the last page
     */
    List<CreditLot> openLotsOldestFirst(UUID customerAccountId, int page, int size);

    /** @return the lots created by a journal */
    List<CreditLot> lotsBySourceJournal(UUID journalId);

    /** @return the lots with these ids, by id */
    Map<UUID, CreditLot> lotsByIds(Collection<UUID> ids);

    void insertAllocation(LotAllocation allocation);

    void updateAllocation(LotAllocation allocation);

    /** @return the allocations recorded against a journal, in creation order */
    List<LotAllocation> allocationsByJournal(UUID journalId);

    /** @return the HELD allocations of a hold, in creation order */
    List<LotAllocation> heldAllocations(UUID holdId);
}
