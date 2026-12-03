package com.railcab.train.cancellation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Locale;

import static com.railcab.train.cancellation.CancellationConstants.*;

/**
 * IRCTC cancellation fee rules, in {@link BigDecimal} (scale 2, HALF_UP). Pure functions with no HTTP or
 * database access, so every rule is unit-tested on its own.
 *
 * <p>Rules (rupees, per passenger):
 * <ul>
 *   <li>Waitlisted ticket (Rule 2(a)): flat 20.</li>
 *   <li>Confirmed Tatkal: no refund (the whole fare is the charge).</li>
 *   <li>Rule 1(a): more than 48 hours before departure: the class's flat charge.</li>
 *   <li>Rule 1(b): 12 to 48 hours: the larger of 25% of the fare and the flat charge.</li>
 *   <li>Rule 1(c): 4 to 12 hours: the larger of 50% of the fare and the flat charge.</li>
 *   <li>Rule 1(d): under 4 hours: no refund.</li>
 * </ul>
 * GST of 5% is added to the charge, and the total charge never exceeds the fare.
 */
public final class CancellationCharges {

    private CancellationCharges() {
    }

    /** Which rule produced a charge. */
    public enum Rule { WAITLISTED, TATKAL, OVER_48_HOURS, BETWEEN_12_AND_48_HOURS, BETWEEN_4_AND_12_HOURS, UNDER_4_HOURS }

    /**
     * Charge for one passenger.
     *
     * @param fare               the passenger's fare
     * @param cancellationCharge charge including GST, capped at the fare
     * @param refundAmount       fare minus charge, never negative
     * @param rule               rule applied
     */
    public record PassengerCharge(BigDecimal fare, BigDecimal cancellationCharge, BigDecimal refundAmount, Rule rule) {
    }

    /**
     * Computes the charge for one passenger.
     *
     * @param jClass         journey class, e.g. {@code 3A} (unknown classes use the default flat charge)
     * @param tatkal         true for a Tatkal quota ticket
     * @param waitlisted     true when the passenger is waitlisted
     * @param fare           the passenger's fare
     * @param untilDeparture time left before departure (negative when already departed)
     * @return the charge
     */
    public static PassengerCharge forPassenger(String jClass, boolean tatkal, boolean waitlisted, BigDecimal fare,
                                               Duration untilDeparture) {
        BigDecimal safeFare = money(fare == null ? BigDecimal.ZERO : fare.max(BigDecimal.ZERO));
        BigDecimal flat = flatCharge(jClass);
        BigDecimal base;
        Rule rule;
        if (waitlisted) {
            base = WAITLISTED_CHARGE;
            rule = Rule.WAITLISTED;
        } else if (tatkal) {
            base = safeFare;
            rule = Rule.TATKAL;
        } else if (untilDeparture.compareTo(BAND_48_HOURS) > 0) {
            base = flat;
            rule = Rule.OVER_48_HOURS;
        } else if (untilDeparture.compareTo(BAND_12_HOURS) > 0) {
            base = safeFare.multiply(QUARTER).max(flat);
            rule = Rule.BETWEEN_12_AND_48_HOURS;
        } else if (untilDeparture.compareTo(BAND_4_HOURS) > 0) {
            base = safeFare.multiply(HALF).max(flat);
            rule = Rule.BETWEEN_4_AND_12_HOURS;
        } else {
            base = safeFare;
            rule = Rule.UNDER_4_HOURS;
        }
        BigDecimal charge = withGst(base).min(safeFare);
        BigDecimal refund = money(safeFare.subtract(charge)).max(BigDecimal.ZERO.setScale(2));
        return new PassengerCharge(safeFare, charge, refund, rule);
    }

    /**
     * Pre-booking estimate for a whole fare (no per-passenger status): the same bands without the
     * waitlist rule.
     *
     * @param jClass         journey class
     * @param tatkal         true for a Tatkal quota ticket
     * @param totalFare      the whole fare
     * @param untilDeparture time left before departure
     * @return the charge for the whole fare
     */
    public static PassengerCharge forWholeFare(String jClass, boolean tatkal, BigDecimal totalFare, Duration untilDeparture) {
        return forPassenger(jClass, tatkal, false, totalFare, untilDeparture);
    }

    /**
     * Charge as a percentage of the fare.
     *
     * @return {@code charge / fare * 100} at scale 2, or zero when the fare is zero
     */
    public static BigDecimal chargesPercent(BigDecimal charge, BigDecimal fare) {
        if (fare == null || fare.signum() <= 0 || charge == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        return charge.multiply(HUNDRED).divide(fare, 2, RoundingMode.HALF_UP);
    }

    /**
     * Charges the customer can never get back on cancellation: IRCTC convenience fee (with its tax), the
     * agent service charge and the payment gateway charge (with its GST).
     */
    public static BigDecimal nonRefundable(BigDecimal wpServiceCharge, BigDecimal wpServiceTax,
                                           BigDecimal agentServiceCharge, BigDecimal paymentFee,
                                           BigDecimal paymentFeeGst) {
        return money(nz(wpServiceCharge).add(nz(wpServiceTax)).add(nz(agentServiceCharge))
                .add(nz(paymentFee)).add(nz(paymentFeeGst)));
    }

    /**
     * Estimated refund for the pre-booking estimate: what was paid minus non-refundable charges and the
     * cancellation charge; when nothing was paid yet, the fare minus the cancellation charge. Never negative.
     */
    public static BigDecimal estimatedRefund(BigDecimal paidAmount, BigDecimal totalFare, BigDecimal nonRefundable,
                                             BigDecimal cancellationCharge) {
        BigDecimal result = nz(paidAmount).signum() > 0
                ? nz(paidAmount).subtract(nz(nonRefundable)).subtract(nz(cancellationCharge))
                : nz(totalFare).subtract(nz(cancellationCharge));
        return money(result.max(BigDecimal.ZERO));
    }

    /** The class's flat charge, before GST. */
    public static BigDecimal flatCharge(String jClass) {
        String key = jClass == null ? "" : jClass.toUpperCase(Locale.ROOT);
        return FLAT_CHARGE_BY_CLASS.getOrDefault(key, DEFAULT_FLAT_CHARGE);
    }

    /** {@code base + 5% GST}, scale 2. */
    public static BigDecimal withGst(BigDecimal base) {
        BigDecimal gst = money(base.multiply(GST_RATE));
        return money(base.add(gst));
    }

    /** Scale 2, HALF_UP. */
    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
