package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.railcab.franchise.domain.FranchiseException;

/**
 * Shares a refund of a sale between the sale's ledger entries in proportion to what each entry booked, so a part refund takes back
 * the same fraction of the platform's, the owner's, the agent's and the tax share. Pure: no clock, no lookups, money only as
 * {@link BigDecimal} to two decimals.
 *
 * <ul>
 *   <li>Each entry gives back {@code booked x refund / gross}, rounded half-up to the paisa and never more than it still has.</li>
 *   <li>The paisa left over by rounding is given back by the entry with the most left, so the parts add up to the refund exactly.</li>
 *   <li>A refund of everything still left gives every entry's whole remainder back, with no rounding at all.</li>
 * </ul>
 */
public final class RefundSplit {

    private RefundSplit() {
    }

    /**
     * @param originals the sale's original entries (positive amounts)
     * @param refunded  what earlier refunds already took back from each original entry, by entry id (negative or positive: the
     *                  absolute value counts); missing means nothing
     * @param refund    the amount to give back now, above zero
     * @return the part each original entry gives back now (positive, by entry id, in the originals' order); entries giving back
     *         nothing are left out
     * @throws FranchiseException (INVALID) when the refund is zero or less, or more than the sale has left
     */
    public static Map<String, BigDecimal> split(List<LedgerEntry> originals, Map<String, BigDecimal> refunded, BigDecimal refund) {
        if (refund == null || refund.signum() <= 0) {
            throw FranchiseException.invalid("The amount to refund must be above zero");
        }
        BigDecimal amount = refund.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal gross = BigDecimal.ZERO;
        Map<String, BigDecimal> left = new LinkedHashMap<>();
        for (LedgerEntry entry : originals) {
            BigDecimal taken = refunded == null ? BigDecimal.ZERO : refunded.getOrDefault(entry.id(), BigDecimal.ZERO).abs();
            gross = gross.add(entry.amount());
            left.put(entry.id(), entry.amount().subtract(taken).max(BigDecimal.ZERO));
        }
        BigDecimal totalLeft = left.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(totalLeft) > 0) {
            throw FranchiseException.invalid("Only " + totalLeft.toPlainString() + " of this sale is left to refund");
        }
        Map<String, BigDecimal> parts = new LinkedHashMap<>();
        if (amount.compareTo(totalLeft) == 0) {
            left.forEach((id, rest) -> {
                if (rest.signum() > 0) {
                    parts.put(id, rest);
                }
            });
            return parts;
        }
        BigDecimal given = BigDecimal.ZERO;
        for (LedgerEntry entry : originals) {
            BigDecimal part = entry.amount().multiply(amount)
                    .divide(gross, CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP)
                    .min(left.get(entry.id()));
            parts.put(entry.id(), part);
            given = given.add(part);
        }
        settleRounding(parts, left, amount.subtract(given));
        parts.values().removeIf(part -> part.signum() == 0);
        return parts;
    }

    /** Moves the rounding difference onto the entries with the most room (or the most given, when too much was given). */
    private static void settleRounding(Map<String, BigDecimal> parts, Map<String, BigDecimal> left, BigDecimal difference) {
        BigDecimal rest = difference;
        List<String> ids = new ArrayList<>(parts.keySet());
        while (rest.signum() != 0) {
            boolean more = rest.signum() > 0;
            String pick = null;
            BigDecimal best = BigDecimal.ZERO;
            for (String id : ids) {
                BigDecimal room = more ? left.get(id).subtract(parts.get(id)) : parts.get(id);
                if (room.compareTo(best) > 0) {
                    best = room;
                    pick = id;
                }
            }
            if (pick == null) {
                throw new IllegalStateException("The refund could not be shared between the sale's entries");
            }
            BigDecimal step = rest.abs().min(best);
            parts.put(pick, more ? parts.get(pick).add(step) : parts.get(pick).subtract(step));
            rest = more ? rest.subtract(step) : rest.add(step);
        }
    }
}
