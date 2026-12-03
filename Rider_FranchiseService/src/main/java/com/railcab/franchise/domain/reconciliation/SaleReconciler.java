package com.railcab.franchise.domain.reconciliation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Compares one day of Franchise's split log with Wallet's SALE journals (pure, no I/O). Every Franchise sale of the day is compared
 * with Wallet's journal of the same event id, whatever day Wallet posted it; every Wallet journal of the day that Franchise has on no
 * day is missing in Franchise. A sale reversed on both sides agrees; reversed on one side only is an amount difference. A Wallet
 * journal Franchise split on another day is checked on that day, not here.
 */
public final class SaleReconciler {

    /** Per vertical of the day: what each side holds and how many sales agree. */
    public record VerticalTotal(String vertical, int franchiseCount, BigDecimal franchiseGross, int walletCount, BigDecimal walletGross,
                                int matched, int mismatched) {
    }

    /** One sale that does not agree; a gross is null on the side that does not have the sale. */
    public record Mismatch(String eventId, String vertical, MismatchType type, BigDecimal franchiseGross, BigDecimal walletGross,
                           String detail) {
    }

    /** The day's outcome. */
    public record Result(int franchiseEvents, int walletEvents, int matched, List<VerticalTotal> verticals, List<Mismatch> mismatches,
                         boolean truncated) {
        public Result {
            verticals = List.copyOf(verticals);
            mismatches = List.copyOf(mismatches);
        }

        public boolean agrees() {
            return mismatches.isEmpty();
        }
    }

    private SaleReconciler() {
    }

    /**
     * @param franchiseOfDay   Franchise's sales split on the day
     * @param walletById       Wallet's journals of those sales' event ids (any day), by event id
     * @param walletOfDay      Wallet's journals posted on the day
     * @param franchiseElsewhere event ids of {@code walletOfDay} that Franchise split on another day
     * @param truncated        either side held more of the day than one run reads
     */
    public static Result reconcile(Collection<SaleSplit> franchiseOfDay, Map<String, SaleSplit> walletById, Collection<SaleSplit> walletOfDay,
                                   Set<String> franchiseElsewhere, boolean truncated) {
        Map<String, Tally> tallies = new TreeMap<>();
        List<Mismatch> mismatches = new ArrayList<>();
        Set<String> franchiseIds = new TreeSet<>();
        int matched = 0;
        for (SaleSplit f : franchiseOfDay) {
            franchiseIds.add(f.eventId());
            Tally tally = tallies.computeIfAbsent(f.vertical(), v -> new Tally());
            tally.franchiseCount++;
            tally.franchiseGross = tally.franchiseGross.add(f.gross());
            Mismatch mismatch = compare(f, walletById.get(f.eventId()));
            if (mismatch == null) {
                matched++;
                tally.matched++;
            } else {
                mismatches.add(mismatch);
                tally.mismatched++;
            }
        }
        for (SaleSplit w : walletOfDay) {
            Tally tally = tallies.computeIfAbsent(w.vertical(), v -> new Tally());
            tally.walletCount++;
            tally.walletGross = tally.walletGross.add(w.gross());
            if (!franchiseIds.contains(w.eventId()) && !franchiseElsewhere.contains(w.eventId()) && !w.reversed()) {
                mismatches.add(new Mismatch(w.eventId(), w.vertical(), MismatchType.MISSING_IN_FRANCHISE, null, w.gross(),
                        "booked in Wallet, not split in Franchise"));
                tally.mismatched++;
            }
        }
        List<VerticalTotal> verticals = new ArrayList<>();
        tallies.forEach((vertical, t) -> verticals.add(new VerticalTotal(vertical, t.franchiseCount, t.franchiseGross, t.walletCount,
                t.walletGross, t.matched, t.mismatched)));
        return new Result(franchiseOfDay.size(), walletOfDay.size(), matched, verticals, mismatches, truncated);
    }

    /** One Franchise sale against Wallet's journal of the same event id; null when they agree. */
    static Mismatch compare(SaleSplit f, SaleSplit w) {
        if (w == null) {
            return f.reversed() ? null
                    : new Mismatch(f.eventId(), f.vertical(), MismatchType.MISSING_IN_WALLET, f.gross(), null, "split in Franchise, not booked in Wallet");
        }
        if (f.reversed() || w.reversed()) {
            if (f.reversed() && w.reversed()) {
                return null;
            }
            return new Mismatch(f.eventId(), f.vertical(), MismatchType.AMOUNT_DIFFERS, f.gross(), w.gross(),
                    f.reversed() ? "reversed in Franchise, still posted in Wallet" : "reversed in Wallet, still split in Franchise");
        }
        List<String> differences = new ArrayList<>();
        if (!f.vertical().equals(w.vertical())) {
            differences.add("vertical " + w.vertical() + " in Wallet, " + f.vertical() + " in Franchise");
        }
        if (f.gross().compareTo(w.gross()) != 0) {
            differences.add("gross " + w.gross() + " in Wallet, " + f.gross() + " in Franchise");
            return new Mismatch(f.eventId(), f.vertical(), MismatchType.AMOUNT_DIFFERS, f.gross(), w.gross(), String.join("; ", differences));
        }
        Set<String> keys = new TreeSet<>(f.shares().keySet());
        keys.addAll(w.shares().keySet());
        for (String key : keys) {
            BigDecimal inFranchise = f.shares().getOrDefault(key, BigDecimal.ZERO);
            BigDecimal inWallet = w.shares().getOrDefault(key, BigDecimal.ZERO);
            if (inFranchise.compareTo(inWallet) != 0) {
                differences.add(key + ": " + inWallet + " in Wallet, " + inFranchise + " in Franchise");
            }
        }
        // same gross: what differs is how it was split (or which vertical it was booked under)
        return differences.isEmpty() ? null
                : new Mismatch(f.eventId(), f.vertical(), MismatchType.SPLIT_DIFFERS, f.gross(), w.gross(), String.join("; ", differences));
    }

    private static final class Tally {
        private int franchiseCount;
        private BigDecimal franchiseGross = SaleSplit.money(BigDecimal.ZERO);
        private int walletCount;
        private BigDecimal walletGross = SaleSplit.money(BigDecimal.ZERO);
        private int matched;
        private int mismatched;
    }
}
