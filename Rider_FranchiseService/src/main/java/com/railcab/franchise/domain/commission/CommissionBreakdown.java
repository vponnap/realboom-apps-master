package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.util.List;

/**
 * What a payment is shared into. {@code base} is the amount without GST; the allocations add up to exactly the base,
 * and {@code gst} is booked to the tax account, not shared.
 */
public record CommissionBreakdown(BigDecimal gross, BigDecimal base, BigDecimal gst, List<Allocation> allocations) {

    /** One party's amount (zero is kept, so a plan's lines are all visible). */
    public record Allocation(CommissionParty party, BigDecimal amount) {
    }

    public CommissionBreakdown {
        allocations = List.copyOf(allocations);
    }

    /** What the party gets; zero when the plan has no line for it. */
    public BigDecimal amountOf(CommissionParty party) {
        return allocations.stream().filter(a -> a.party() == party).map(Allocation::amount).findFirst()
                .orElse(BigDecimal.ZERO.setScale(CommissionConstants.MONEY_SCALE));
    }

    /** The sum of all allocations: always equal to the base. */
    public BigDecimal allocatedTotal() {
        return allocations.stream().map(Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
