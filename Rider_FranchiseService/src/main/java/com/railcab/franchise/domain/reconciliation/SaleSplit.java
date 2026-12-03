package com.railcab.franchise.domain.reconciliation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.SaleShares;

/**
 * One sale as one side recorded it: its vertical (the request / event type), gross and every share keyed {@code PARTY/person} (or
 * {@code PARTY/-} for a share booked to a role), and whether it was reversed as a whole.
 */
public record SaleSplit(String eventId, String vertical, BigDecimal gross, Map<String, BigDecimal> shares, boolean reversed) {

    public SaleSplit {
        shares = java.util.Collections.unmodifiableMap(new TreeMap<>(shares));
    }

    /** The sale as Franchise's split log has it: the original entries of one event; the gross is their sum. */
    public static SaleSplit fromLedger(List<LedgerEntry> originals, boolean reversed) {
        LedgerEntry first = originals.get(0);
        Map<String, BigDecimal> shares = new TreeMap<>();
        for (LedgerEntry entry : originals) {
            String who = walletPartyId(entry);
            shares.merge(entry.party().name() + "/" + (who == null ? ReconciliationConstants.NO_PERSON : who), money(entry.amount()),
                    BigDecimal::add);
        }
        BigDecimal gross = shares.values().stream().reduce(money(BigDecimal.ZERO), BigDecimal::add);
        return new SaleSplit(first.eventId(), first.eventType(), gross, shares, reversed);
    }

    /** The sale as Wallet's SALE journal has it. */
    public static SaleSplit fromWallet(WalletSaleJournals.Sale sale) {
        Map<String, BigDecimal> shares = new TreeMap<>();
        for (WalletSaleJournals.Share share : sale.shares()) {
            String person = share.userId() == null || share.userId().isBlank() ? ReconciliationConstants.NO_PERSON : share.userId();
            shares.merge(share.party() + "/" + person, money(share.amount()), BigDecimal::add);
        }
        return new SaleSplit(sale.eventId(), sale.requestType(), money(sale.gross()), shares,
                ReconciliationConstants.WALLET_REVERSED.equals(sale.status()));
    }

    /**
     * Who Wallet books the entry's share to: a franchise sale's OWNER share goes to the franchise (its id, sale request v2); every
     * other share to the person the entry names, or to no one.
     */
    public static String walletPartyId(LedgerEntry entry) {
        return entry.party() == CommissionParty.OWNER ? SaleShares.partyId(entry) : SaleShares.person(entry);
    }

    static BigDecimal money(BigDecimal amount) {
        return (amount == null ? BigDecimal.ZERO : amount).setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
