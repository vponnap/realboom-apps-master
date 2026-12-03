package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.WalletPosting;

/**
 * Compares the franchise ledger with the one SALE journal per sale in Wallet, over a time window (docs/OPERATING_MODEL_DESIGN.md,
 * section 6, part 4d): run during the trial period before the franchise ledger stops being written. Each ledger event is compared
 * with Wallet's journal of the same event id: request type, gross and every share (party, person, amount). A reversed ledger event
 * must not be posted in Wallet. Sales still credited the old way (no payment sent) are counted as not in Wallet, not as wrong.
 */
@Service
public class SaleJournalCheckService {

    /** What one event's comparison found. */
    public enum Outcome { MATCHED, NOT_IN_WALLET, DIFFERENT }

    /** One event that did not match, and how. */
    public record EventCheck(String eventId, String eventType, Outcome outcome, List<String> differences) {
    }

    /**
     * @param events      the events that did not match (at most {@link #MAX_REPORTED})
     * @param truncated   true when the window held more ledger entries than one check reads; narrow the window
     */
    public record Report(Instant from, Instant to, int checked, int matched, int notInWallet, int different, boolean truncated,
                         List<EventCheck> events) {
    }

    static final int PAGE_SIZE = Paging.MAX_SIZE;
    static final int MAX_PAGES = 10;
    static final int LOOKUP_BATCH = 100;
    static final int MAX_REPORTED = 100;

    private final LedgerStore ledger;
    private final WalletPosting wallet;

    public SaleJournalCheckService(LedgerStore ledger, WalletPosting wallet) {
        this.ledger = ledger;
        this.wallet = wallet;
    }

    public Report check(String tenantId, Instant from, Instant to) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw FranchiseException.invalid("from must be before to");
        }
        Map<String, List<LedgerEntry>> byEvent = new LinkedHashMap<>();
        Map<String, Boolean> reversed = new LinkedHashMap<>();
        boolean truncated = false;
        for (int page = 0; ; page++) {
            if (page == MAX_PAGES) {
                truncated = true;
                break;
            }
            Paging.Result<LedgerEntry> result = ledger.search(tenantId, new LedgerStore.Filter(null, null, null, null, from, to),
                    new Paging.Query(page, PAGE_SIZE));
            for (LedgerEntry entry : result.items()) {
                if (entry.reversesEntryId() != null) {
                    reversed.put(entry.eventId().substring(CommissionConstants.REVERSAL_EVENT_PREFIX.length()), true);
                } else {
                    byEvent.computeIfAbsent(entry.eventId(), id -> new ArrayList<>()).add(entry);
                }
            }
            if ((long) (page + 1) * PAGE_SIZE >= result.totalElements()) {
                break;
            }
        }
        Map<String, WalletPosting.BookedSale> booked = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>(byEvent.keySet());
        for (int i = 0; i < ids.size(); i += LOOKUP_BATCH) {
            for (WalletPosting.BookedSale sale : wallet.bookedSales(tenantId, ids.subList(i, Math.min(ids.size(), i + LOOKUP_BATCH)))) {
                booked.put(sale.eventId(), sale);
            }
        }
        int matched = 0;
        int notInWallet = 0;
        int different = 0;
        List<EventCheck> reported = new ArrayList<>();
        for (Map.Entry<String, List<LedgerEntry>> event : byEvent.entrySet()) {
            EventCheck check = compare(event.getKey(), event.getValue(), reversed.containsKey(event.getKey()), booked.get(event.getKey()));
            switch (check.outcome()) {
                case MATCHED -> matched++;
                case NOT_IN_WALLET -> notInWallet++;
                case DIFFERENT -> different++;
            }
            if (check.outcome() != Outcome.MATCHED && reported.size() < MAX_REPORTED) {
                reported.add(check);
            }
        }
        return new Report(from, to, byEvent.size(), matched, notInWallet, different, truncated, reported);
    }

    /** One event: the ledger's own entries against Wallet's journal of the same event id. */
    static EventCheck compare(String eventId, List<LedgerEntry> entries, boolean reversedInLedger, WalletPosting.BookedSale sale) {
        String eventType = entries.get(0).eventType();
        boolean postedInWallet = sale != null && !"REVERSED".equals(sale.status());
        if (reversedInLedger) {
            return postedInWallet
                    ? new EventCheck(eventId, eventType, Outcome.DIFFERENT, List.of("reversed in the ledger but still posted in Wallet"))
                    : new EventCheck(eventId, eventType, Outcome.MATCHED, List.of());
        }
        if (!postedInWallet) {
            return new EventCheck(eventId, eventType, Outcome.NOT_IN_WALLET, List.of());
        }
        List<String> differences = new ArrayList<>();
        if (!eventType.equals(sale.requestType())) {
            differences.add("request type " + sale.requestType() + " in Wallet, " + eventType + " in the ledger");
        }
        Map<String, BigDecimal> ledgerShares = new TreeMap<>();
        for (LedgerEntry entry : entries) {
            // a franchise sale's OWNER share is booked to the franchise (sale request v2), every other share to its person
            String who = com.railcab.franchise.domain.reconciliation.SaleSplit.walletPartyId(entry);
            ledgerShares.merge(entry.party().name() + "/" + (who == null ? "-" : who), money(entry.amount()), BigDecimal::add);
        }
        Map<String, BigDecimal> walletShares = new TreeMap<>();
        for (WalletPosting.SaleShare share : sale.shares()) {
            walletShares.merge(share.party().name() + "/" + (share.userId() == null ? "-" : share.userId()), money(share.amount()), BigDecimal::add);
        }
        BigDecimal ledgerGross = ledgerShares.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sale.gross() == null || ledgerGross.compareTo(sale.gross()) != 0) {
            differences.add("gross " + sale.gross() + " in Wallet, " + ledgerGross + " in the ledger");
        }
        for (String key : union(ledgerShares, walletShares)) {
            BigDecimal inLedger = ledgerShares.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal inWallet = walletShares.getOrDefault(key, BigDecimal.ZERO);
            if (inLedger.compareTo(inWallet) != 0) {
                differences.add(key + ": " + inWallet + " in Wallet, " + inLedger + " in the ledger");
            }
        }
        return new EventCheck(eventId, eventType, differences.isEmpty() ? Outcome.MATCHED : Outcome.DIFFERENT, differences);
    }

    private static List<String> union(Map<String, BigDecimal> a, Map<String, BigDecimal> b) {
        TreeMap<String, Boolean> keys = new TreeMap<>();
        a.keySet().forEach(k -> keys.put(k, true));
        b.keySet().forEach(k -> keys.put(k, true));
        return new ArrayList<>(keys.keySet());
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
