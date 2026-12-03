package com.railcab.ims.ledger;

import org.springframework.stereotype.Component;

import com.railcab.ims.item.ItemStockStatusPort;

/** Answers the item module's ledger-shaped questions from the ledger's own repositories (DIP: item owns the port, ledger provides the adapter). */
@Component
public class ItemStockStatusAdapter implements ItemStockStatusPort {

    private final MovementRepository movementRepository;
    private final StockBucketBalanceRepository balanceRepository;

    public ItemStockStatusAdapter(MovementRepository movementRepository, StockBucketBalanceRepository balanceRepository) {
        this.movementRepository = movementRepository;
        this.balanceRepository = balanceRepository;
    }

    @Override
    public boolean hasAnyMovement(String itemId) {
        return movementRepository.existsByItemId(itemId);
    }

    @Override
    public boolean isOnHandZero(String itemId) {
        return balanceRepository.isOnHandZeroForItem(itemId);
    }
}
