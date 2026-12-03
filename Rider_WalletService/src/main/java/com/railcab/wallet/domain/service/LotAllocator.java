package com.railcab.wallet.domain.service;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.Money;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws an amount from a customer's lots, oldest first (FIFO). Pure: it only computes the draws; the posting
 * service applies them.
 */
public final class LotAllocator {

    /**
     * One draw from one lot.
     *
     * @param lot    lot drawn from (as it was before the draw)
     * @param amount amount drawn (positive)
     */
    public record Draw(CreditLot lot, Money amount) {
    }

    /**
     * @param lotsOldestFirst open lots ordered oldest first
     * @param amount          amount to draw (positive)
     * @return the draws, oldest lot first
     * @throws WalletDomainException INSUFFICIENT_BALANCE when the lots hold less than {@code amount}
     */
    public List<Draw> drawFifo(List<CreditLot> lotsOldestFirst, Money amount) {
        amount.requirePositive();
        List<Draw> draws = new ArrayList<>();
        Money left = amount;
        for (CreditLot lot : lotsOldestFirst) {
            if (!left.isPositive()) {
                break;
            }
            if (!lot.remainingAmount().isPositive()) {
                continue;
            }
            Money take = lot.remainingAmount().min(left);
            draws.add(new Draw(lot, take));
            left = left.minus(take);
        }
        if (left.isPositive()) {
            throw new WalletDomainException(WalletErrorCode.INSUFFICIENT_BALANCE,
                    "Not enough credits in the wallet's lots");
        }
        return draws;
    }
}
