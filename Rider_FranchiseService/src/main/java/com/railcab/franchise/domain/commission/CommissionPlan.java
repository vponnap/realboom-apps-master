package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;

/**
 * How a payment of one vertical (an application code such as MATRIMONY or RIDE) is shared, for one scope and period. A new
 * rate is a new {@code version}; entries already posted keep the version they were computed with.
 *
 * <p>Lines are a set of parties from the closed {@link CommissionParty} list. A FIXED line takes a money amount per payment
 * and is taken off the base first; the PERCENTAGE lines (and the remainder party's own line) then share what is left and must
 * add up to 10000 basis points of it. The remainder party gets whatever the other lines leave, so the shares always add up
 * to the base. With no FIXED line this is the plain "lines add up to 10000" rule.
 *
 * @param scope                where the plan applies; its vertical is the payment's vertical
 * @param version              1, 2, ... within the scope
 * @param gstRateBp            GST in basis points for INCLUSIVE and EXCLUSIVE, null when GST does not apply
 * @param gstTreatment         whether the amount paid already contains GST, GST is added on top, or there is none
 * @param roundingMode         how every non-remainder line is rounded to two decimals
 * @param remainderParty       the party that gets whatever the other lines leave (needs an active PERCENTAGE line)
 * @param cashbackCondition    when the member cashback is earned
 * @param unearnedCashbackParty who gets the cashback when it was not earned
 * @param agentMinBp           lowest basis points an active percentage AGENT line may have, null for no bound
 * @param agentMaxBp           highest basis points an active percentage AGENT line may have, null for no bound
 * @param lines                the shares; a REFERRER line, if present, must be 0 (the referral rate comes from the referral plan and is carved
 *                             out of the remainder party's share)
 */
public record CommissionPlan(String id, String tenantId, RuleScope scope, int version, LocalDate effectiveFrom, LocalDate effectiveTo,
                             Integer gstRateBp, GstTreatment gstTreatment, RoundingMode roundingMode, CommissionParty remainderParty,
                             CashbackCondition cashbackCondition, CommissionParty unearnedCashbackParty, Integer agentMinBp,
                             Integer agentMaxBp, List<PlanLine> lines) {

    /** One party's share: basis points of the base (PERCENTAGE) or a fixed amount per payment (FIXED), optionally held to an amount range. */
    public record PlanLine(CommissionParty party, FeeValueType valueType, int basisPoints, BigDecimal fixedAmount, BigDecimal minAmount,
                           BigDecimal maxAmount, boolean active) {

        public PlanLine {
            fixedAmount = fixedAmount == null ? null : fixedAmount.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
            minAmount = minAmount == null ? null : minAmount.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
            maxAmount = maxAmount == null ? null : maxAmount.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        }

        /** An active percentage line with a range. */
        public PlanLine(CommissionParty party, int basisPoints, BigDecimal minAmount, BigDecimal maxAmount) {
            this(party, FeeValueType.PERCENTAGE, basisPoints, null, minAmount, maxAmount, true);
        }

        /** An active percentage line. */
        public PlanLine(CommissionParty party, int basisPoints) {
            this(party, basisPoints, null, null);
        }

        /** An active fixed-amount line. */
        public static PlanLine fixed(CommissionParty party, BigDecimal amount) {
            return new PlanLine(party, FeeValueType.FIXED, 0, amount, null, null, true);
        }

        /** True for a line that takes a fixed amount. */
        public boolean isFixed() {
            return valueType == FeeValueType.FIXED;
        }
    }

    /** A plan whose GST is given as a fraction (for example 0.18) and a flag; zero means no GST. */
    public CommissionPlan(String id, String tenantId, String vertical, int version, LocalDate effectiveFrom, LocalDate effectiveTo,
                          BigDecimal gstRate, boolean gstInclusive, RoundingMode roundingMode, CommissionParty remainderParty,
                          List<PlanLine> lines) {
        this(id, tenantId, RuleScope.ofVertical(vertical), version, effectiveFrom, effectiveTo, bpOf(gstRate),
                gstRate != null && gstRate.signum() > 0 ? (gstInclusive ? GstTreatment.INCLUSIVE : GstTreatment.EXCLUSIVE)
                        : GstTreatment.NOT_APPLICABLE, roundingMode, remainderParty, CashbackCondition.ALWAYS, CommissionParty.PLATFORM,
                null, null, lines);
    }

    public CommissionPlan {
        lines = List.copyOf(lines);
        validate(id, scope, version, effectiveFrom, effectiveTo, gstRateBp, gstTreatment, roundingMode, remainderParty, cashbackCondition,
                unearnedCashbackParty, agentMinBp, agentMaxBp, lines);
    }

    /** The vertical the plan is for. */
    public String vertical() {
        return scope.vertical();
    }

    /** GST as a fraction (zero when it does not apply). */
    public BigDecimal gstRate() {
        return gstRateBp == null ? BigDecimal.ZERO : BigDecimal.valueOf(gstRateBp).movePointLeft(4);
    }

    /** True when the amount paid already contains GST. */
    public boolean gstInclusive() {
        return gstTreatment == GstTreatment.INCLUSIVE;
    }

    /** True when the plan applies on this day. */
    public boolean appliesOn(LocalDate day) {
        return !day.isBefore(effectiveFrom) && (effectiveTo == null || !day.isAfter(effectiveTo));
    }

    /** The same plan with another period. */
    public CommissionPlan withPeriod(LocalDate from, LocalDate to) {
        return new CommissionPlan(id, tenantId, scope, version, from, to, gstRateBp, gstTreatment, roundingMode, remainderParty,
                cashbackCondition, unearnedCashbackParty, agentMinBp, agentMaxBp, lines);
    }

    private static Integer bpOf(BigDecimal rate) {
        if (rate == null || rate.signum() == 0) {
            return null;
        }
        if (rate.signum() < 0) {
            throw FranchiseException.invalid("The plan needs a GST rate of zero or more, a rounding mode and a remainder party");
        }
        return rate.movePointRight(4).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    private static void validate(String id, RuleScope scope, int version, LocalDate from, LocalDate to, Integer gstRateBp,
                                 GstTreatment gstTreatment, RoundingMode roundingMode, CommissionParty remainderParty,
                                 CashbackCondition cashback, CommissionParty unearned, Integer agentMinBp, Integer agentMaxBp,
                                 List<PlanLine> lines) {
        if (id == null || id.isBlank() || scope == null) {
            throw FranchiseException.invalid("A commission plan needs an id and a scope");
        }
        if (version < 1) {
            throw FranchiseException.invalid("The plan version starts at 1");
        }
        if (from == null || (to != null && to.isBefore(from))) {
            throw FranchiseException.invalid("The plan must start on a day and not end before it starts");
        }
        if (gstTreatment == null || roundingMode == null || remainderParty == null || roundingMode == RoundingMode.UNNECESSARY
                || cashback == null || unearned == null) {
            throw FranchiseException.invalid("The plan needs a GST treatment, a rounding mode, a remainder party, a cashback condition and a party for unearned cashback");
        }
        if (remainderParty == CommissionParty.TAX || unearned == CommissionParty.TAX) {
            throw FranchiseException.invalid("The tax party cannot be a remainder or unearned-cashback party");
        }
        if (gstTreatment == GstTreatment.NOT_APPLICABLE ? gstRateBp != null
                : gstRateBp == null || gstRateBp < 1 || gstRateBp > CommissionConstants.BASIS_POINTS_TOTAL) {
            throw FranchiseException.invalid("GST needs a rate of 1 to " + CommissionConstants.BASIS_POINTS_TOTAL
                    + " basis points when it applies and none when it does not");
        }
        if ((agentMinBp != null && agentMinBp < 0) || (agentMaxBp != null && agentMaxBp > CommissionConstants.BASIS_POINTS_TOTAL)
                || (agentMinBp != null && agentMaxBp != null && agentMinBp > agentMaxBp)) {
            throw FranchiseException.invalid("The agent share bounds must be within 0 and " + CommissionConstants.BASIS_POINTS_TOTAL
                    + " basis points, the lowest not above the highest");
        }
        Set<CommissionParty> seen = EnumSet.noneOf(CommissionParty.class);
        int total = 0;
        boolean remainderIsActivePercentage = false;
        for (PlanLine line : lines) {
            validateLine(line, seen);
            if (!line.active()) {
                continue;
            }
            if (!line.isFixed()) {
                total += line.basisPoints();
                remainderIsActivePercentage |= line.party() == remainderParty;
            }
            if (line.party() == CommissionParty.AGENT && !line.isFixed()
                    && ((agentMinBp != null && line.basisPoints() < agentMinBp) || (agentMaxBp != null && line.basisPoints() > agentMaxBp))) {
                throw FranchiseException.invalid("The agent share of " + line.basisPoints() + " basis points is outside the allowed range");
            }
        }
        if (total != CommissionConstants.BASIS_POINTS_TOTAL) {
            throw FranchiseException.invalid("The percentage lines of a plan must add up to " + CommissionConstants.BASIS_POINTS_TOTAL
                    + " basis points (of what is left after the fixed lines), they add up to " + total);
        }
        if (!remainderIsActivePercentage) {
            throw FranchiseException.invalid("The remainder party " + remainderParty + " needs an active percentage line in the plan");
        }
    }

    private static void validateLine(PlanLine line, Set<CommissionParty> seen) {
        if (line.party() == null || line.valueType() == null || !seen.add(line.party())) {
            throw FranchiseException.invalid("Each party appears once in a plan, with a value type");
        }
        if (line.party() == CommissionParty.TAX) {
            throw FranchiseException.invalid("The tax party is booked by the system and cannot be a plan line");
        }
        if (line.isFixed()) {
            if (line.fixedAmount() == null || line.fixedAmount().signum() <= 0 || line.basisPoints() != 0
                    || line.minAmount() != null || line.maxAmount() != null) {
                throw FranchiseException.invalid("A fixed line of " + line.party() + " needs an amount above zero and no basis points or range");
            }
            if (line.party() == CommissionParty.REFERRER) {
                throw FranchiseException.invalid("The referrer share comes from the referral plan, so its line in a commission plan must be 0");
            }
            return;
        }
        if (line.fixedAmount() != null || line.basisPoints() < 0 || line.basisPoints() > CommissionConstants.BASIS_POINTS_TOTAL) {
            throw FranchiseException.invalid("A percentage line of " + line.party() + " needs 0 to " + CommissionConstants.BASIS_POINTS_TOTAL
                    + " basis points and no fixed amount");
        }
        if (line.party() == CommissionParty.REFERRER && line.basisPoints() != 0) {
            throw FranchiseException.invalid("The referrer share comes from the referral plan, so its line in a commission plan must be 0");
        }
        if ((line.minAmount() != null && line.minAmount().signum() < 0) || (line.maxAmount() != null && line.maxAmount().signum() < 0)
                || (line.minAmount() != null && line.maxAmount() != null && line.minAmount().compareTo(line.maxAmount()) > 0)) {
            throw FranchiseException.invalid("The minimum amount of " + line.party() + " is negative or above its maximum");
        }
    }
}
