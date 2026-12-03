package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionBreakdown.Allocation;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.fee.FeeCalculator;
import com.railcab.franchise.domain.fee.FeeCalculator.GstSplit;
import com.railcab.franchise.domain.fee.FeeValueType;

/**
 * Shares a payment between the parties of a {@link CommissionPlan}. Pure: no clock, no lookups, money only as
 * {@link BigDecimal}.
 *
 * <ol>
 * <li>GST is split off first by the plan's treatment ({@link FeeCalculator#splitGst}); the base is the net part and the GST
 *     is booked to the tax party, not shared.</li>
 * <li>FIXED lines are taken off the base first (a plan whose fixed lines exceed the base is refused).</li>
 * <li>Every other active line except the remainder party's is {@code (base - fixed) * basisPoints / 10000}, rounded with the
 *     plan's mode to two decimals and held to the line's minimum and maximum when it has them.</li>
 * <li>The remainder party gets what is left, so the allocations add up to the base to the paisa.</li>
 * <li>A referrer, when there is one and the rate pays something, is paid out of the remainder party's share only (never out
 *     of any other line), and never more than that share.</li>
 * <li>When the plan makes cashback conditional and it was not earned, the cashback goes to the plan's unearned-cashback party.</li>
 * </ol>
 */
public final class CommissionCalculator {

    private CommissionCalculator() {
    }

    /**
     * Shares a payment with a percentage referral rate and cashback that was earned.
     *
     * @param referralBasisPoints the referral plan's rate; used only when {@code hasReferrer}
     * @throws FranchiseException (INVALID) for a payment of zero or less, or lines that leave the remainder party negative
     */
    public static CommissionBreakdown calculate(CommissionPlan plan, BigDecimal gross, boolean hasReferrer, int referralBasisPoints) {
        if (referralBasisPoints < 0 || referralBasisPoints > CommissionConstants.BASIS_POINTS_TOTAL) {
            throw FranchiseException.invalid("The referral rate must be between 0 and " + CommissionConstants.BASIS_POINTS_TOTAL + " basis points");
        }
        return calculate(plan, gross, hasReferrer, ReferralRate.percentage(referralBasisPoints), true);
    }

    /**
     * @param referral       what the referrer earns; used only when {@code hasReferrer}
     * @param cashbackEarned false when the member did not meet the plan's cashback condition that day
     * @throws FranchiseException (INVALID) for a payment of zero or less, or fixed lines or caps that leave the remainder party negative
     */
    public static CommissionBreakdown calculate(CommissionPlan plan, BigDecimal gross, boolean hasReferrer, ReferralRate referral,
                                                boolean cashbackEarned) {
        if (gross == null || gross.signum() <= 0) {
            throw FranchiseException.invalid("The amount to share must be above zero");
        }
        RoundingMode mode = plan.roundingMode();
        BigDecimal exact = gross.setScale(CommissionConstants.MONEY_SCALE, mode);
        GstSplit split = FeeCalculator.splitGst(exact, plan.gstTreatment(), plan.gstRateBp(), mode);
        BigDecimal base = split.net();

        BigDecimal fixedTotal = BigDecimal.ZERO;
        for (PlanLine line : plan.lines()) {
            if (line.active() && line.isFixed()) {
                fixedTotal = fixedTotal.add(line.fixedAmount());
            }
        }
        if (fixedTotal.compareTo(base) > 0) {
            throw FranchiseException.invalid("The fixed lines of the plan take more than the amount to share");
        }
        BigDecimal shareable = base.subtract(fixedTotal);

        List<Allocation> allocations = new ArrayList<>();
        BigDecimal others = BigDecimal.ZERO;
        int remainderIndex = -1;
        for (PlanLine line : plan.lines()) {
            if (!line.active()) {
                continue;
            }
            if (line.isFixed()) {
                allocations.add(new Allocation(line.party(), line.fixedAmount()));
                continue;
            }
            if (line.party() == plan.remainderParty()) {
                remainderIndex = allocations.size();
                allocations.add(new Allocation(line.party(), BigDecimal.ZERO));
                continue;
            }
            BigDecimal amount = hold(share(shareable, line.basisPoints(), mode), line.minAmount(), line.maxAmount());
            others = others.add(amount);
            allocations.add(new Allocation(line.party(), amount));
        }
        BigDecimal remainder = shareable.subtract(others);
        if (remainder.signum() < 0) {
            throw FranchiseException.invalid("The lines of the plan take more than the amount to share");
        }
        BigDecimal referrer = BigDecimal.ZERO.setScale(CommissionConstants.MONEY_SCALE);
        if (hasReferrer && referral != null && !referral.isZero()) {
            BigDecimal wanted = referral.valueType() == FeeValueType.FIXED ? referral.fixedAmount()
                    : hold(share(base, referral.basisPoints(), mode), referral.minAmount(), referral.maxAmount());
            referrer = wanted.min(remainder);
            remainder = remainder.subtract(referrer);
        }
        allocations.set(remainderIndex, new Allocation(plan.remainderParty(), remainder));
        if (hasReferrer && plan.remainderParty() != CommissionParty.REFERRER) {
            allocations.removeIf(a -> a.party() == CommissionParty.REFERRER);
            allocations.add(new Allocation(CommissionParty.REFERRER, referrer));
        }
        if (plan.cashbackCondition() == CashbackCondition.ACTIVE_DAY && !cashbackEarned) {
            moveUnearnedCashback(allocations, plan.unearnedCashbackParty());
        }
        return new CommissionBreakdown(exact, base, split.gst(), allocations);
    }

    /** The cashback line becomes zero and its amount is added to the unearned-cashback party's allocation (created when the plan has none). */
    private static void moveUnearnedCashback(List<Allocation> allocations, CommissionParty unearnedParty) {
        for (int i = 0; i < allocations.size(); i++) {
            Allocation cashback = allocations.get(i);
            if (cashback.party() != CommissionParty.MEMBER_CASHBACK || cashback.amount().signum() == 0
                    || unearnedParty == CommissionParty.MEMBER_CASHBACK) {
                continue;
            }
            allocations.set(i, new Allocation(CommissionParty.MEMBER_CASHBACK, BigDecimal.ZERO.setScale(CommissionConstants.MONEY_SCALE)));
            for (int j = 0; j < allocations.size(); j++) {
                if (allocations.get(j).party() == unearnedParty) {
                    allocations.set(j, new Allocation(unearnedParty, allocations.get(j).amount().add(cashback.amount())));
                    return;
                }
            }
            allocations.add(new Allocation(unearnedParty, cashback.amount()));
            return;
        }
    }

    private static BigDecimal hold(BigDecimal amount, BigDecimal min, BigDecimal max) {
        BigDecimal held = amount;
        if (min != null && held.compareTo(min) < 0) {
            held = min;
        }
        if (max != null && held.compareTo(max) > 0) {
            held = max;
        }
        return held;
    }

    private static BigDecimal share(BigDecimal base, int basisPoints, RoundingMode mode) {
        return base.multiply(BigDecimal.valueOf(basisPoints))
                .divide(BigDecimal.valueOf(CommissionConstants.BASIS_POINTS_TOTAL), CommissionConstants.MONEY_SCALE, mode);
    }
}
