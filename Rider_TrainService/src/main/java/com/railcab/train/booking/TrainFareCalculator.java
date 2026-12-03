package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;

/**
 * Turns an IRCTC fare-enquiry answer into the amounts the customer pays. This is the only place the
 * payable total is computed; clients never supply amounts. All maths is {@link BigDecimal} at scale 2
 * with {@link RoundingMode#HALF_UP}.
 *
 * <p>Total = ticket fare + insurance + IRCTC convenience fee + agent service charge + payment fee +
 * GST on the payment fee. The agent service charge comes from the class commission row (percentage of
 * the ticket fare, or a flat amount) and falls back to a flat default when the class has no row.
 */
@Component
public class TrainFareCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final TrainClassCommissionRepository commissionRepository;
    private final BigDecimal paymentFeePct;
    private final BigDecimal paymentFeeGstPct;
    private final BigDecimal defaultAgentCharge;
    private final BigDecimal cancellationChargesPct;

    /**
     * @param commissionRepository   per-class commission rows
     * @param paymentFeePct          payment gateway fee, percent of fare + convenience fee + insurance
     * @param paymentFeeGstPct       GST percent charged on the payment fee
     * @param defaultAgentCharge     flat agent service charge used when the class has no commission row
     * @param cancellationChargesPct cancellation charge shown in validate-fare, percent of the ticket fare
     */
    public TrainFareCalculator(TrainClassCommissionRepository commissionRepository,
                               @Value("${railcab.train.fees.payment-fee-pct:2.0}") BigDecimal paymentFeePct,
                               @Value("${railcab.train.fees.payment-fee-gst-pct:18}") BigDecimal paymentFeeGstPct,
                               @Value("${railcab.train.fees.default-agent-charge:20}") BigDecimal defaultAgentCharge,
                               @Value("${railcab.train.fees.cancellation-charges-pct:0}") BigDecimal cancellationChargesPct) {
        this.commissionRepository = commissionRepository;
        this.paymentFeePct = paymentFeePct;
        this.paymentFeeGstPct = paymentFeeGstPct;
        this.defaultAgentCharge = defaultAgentCharge;
        this.cancellationChargesPct = cancellationChargesPct;
    }

    /**
     * The computed amounts. {@code total} is IRCTC's own collectible total (shown for reference);
     * {@code paidAmount} is what the customer is charged.
     */
    public record FareQuote(
            BigDecimal fare, BigDecimal baseFare, BigDecimal totalFare, BigDecimal tatkalFare,
            BigDecimal superfastCharge, BigDecimal fuelAmount, BigDecimal reservationCharge,
            BigDecimal cateringCharge, BigDecimal otherCharge, BigDecimal totalConcession,
            BigDecimal serviceTax, BigDecimal wpServiceCharge, BigDecimal wpServiceTax,
            BigDecimal travelInsuranceCharge, BigDecimal travelInsuranceServiceTax,
            BigDecimal total, BigDecimal insuranceCharge, BigDecimal convenienceFee,
            BigDecimal agentServiceCharge, BigDecimal paymentFee, BigDecimal paymentFeeGst,
            BigDecimal paymentFeePct, BigDecimal pgCharges, BigDecimal paidAmount,
            BigDecimal chargesPercent, BigDecimal cancellationCharges, BigDecimal nonRefundableCharges,
            BigDecimal refundableAmount) {
    }

    /**
     * Computes the quote.
     *
     * @param irctc          the IRCTC fare-enquiry answer
     * @param classCode      journey class
     * @param insuranceOpted whether insurance was bought (enables the per-person fallback)
     * @param passengerCount number of passengers (for the insurance fallback)
     * @return the quote
     */
    public FareQuote quote(JsonNode irctc, String classCode, boolean insuranceOpted, int passengerCount) {
        BigDecimal fare = num(irctc, "fare");
        BigDecimal baseFare = num(irctc, "baseFare");
        BigDecimal totalFare = num(irctc, "totalFare");
        BigDecimal tatkalFare = num(irctc, "tatkalFare");
        BigDecimal superfastCharge = num(irctc, "superfastCharge");
        BigDecimal fuelAmount = num(irctc, "fuelAmount");
        BigDecimal reservationCharge = num(irctc, "reservationCharge");
        BigDecimal cateringCharge = num(irctc, "cateringCharge");
        BigDecimal otherCharge = num(irctc, "otherCharge");
        BigDecimal totalConcession = num(irctc, "totalConcession");
        BigDecimal serviceTax = num(irctc, "serviceTax");
        BigDecimal wpServiceCharge = num(irctc, "wpServiceCharge");
        BigDecimal wpServiceTax = num(irctc, "wpServiceTax");
        BigDecimal insuranceBase = num(irctc, "travelInsuranceCharge");
        BigDecimal insuranceTax = num(irctc, "travelInsuranceServiceTax");
        BigDecimal collectible = num(irctc, "totalCollectibleAmount");
        BigDecimal total = collectible.signum() == 0 ? fare : collectible;

        BigDecimal insuranceCharge = round2(insuranceBase.add(insuranceTax));
        if (insuranceCharge.signum() == 0 && insuranceOpted) {
            insuranceCharge = insuranceFallback(irctc, passengerCount);
        }
        BigDecimal convenienceFee = round2(wpServiceCharge.add(wpServiceTax));

        BigDecimal agentServiceCharge = agentCharge(classCode, totalFare);

        BigDecimal pgBase = totalFare.add(convenienceFee).add(insuranceCharge);
        BigDecimal paymentFee = percentOf(pgBase, paymentFeePct);
        BigDecimal paymentFeeGst = percentOf(paymentFee, paymentFeeGstPct);
        BigDecimal pgCharges = round2(paymentFee.add(paymentFeeGst));
        BigDecimal paidAmount = round2(totalFare.add(insuranceCharge).add(convenienceFee)
                .add(agentServiceCharge).add(pgCharges));

        BigDecimal cancellationCharges = percentOf(totalFare, cancellationChargesPct);
        BigDecimal refundable = round2(totalFare.subtract(cancellationCharges)).max(BigDecimal.ZERO.setScale(2));

        return new FareQuote(round2(fare), round2(baseFare), round2(totalFare), round2(tatkalFare),
                round2(superfastCharge), round2(fuelAmount), round2(reservationCharge),
                round2(cateringCharge), round2(otherCharge), round2(totalConcession),
                round2(serviceTax), round2(wpServiceCharge), round2(wpServiceTax),
                round2(insuranceBase), round2(insuranceTax),
                round2(total), insuranceCharge, convenienceFee, agentServiceCharge, paymentFee, paymentFeeGst,
                round2(paymentFeePct), pgCharges, paidAmount, round2(cancellationChargesPct), cancellationCharges,
                convenienceFee, refundable);
    }

    private BigDecimal agentCharge(String classCode, BigDecimal totalFare) {
        Optional<TrainClassCommission> row = commissionRepository.findByClassCode(classCode.toUpperCase(Locale.ROOT));
        BigDecimal value = row.map(TrainClassCommission::getCommissionValue).orElse(defaultAgentCharge);
        boolean percentage = row.map(r -> "percentage".equalsIgnoreCase(r.getCommissionType())).orElse(false);
        return percentage ? percentOf(totalFare, value) : round2(value);
    }

    private static BigDecimal insuranceFallback(JsonNode irctc, int passengerCount) {
        String message = irctc.path("bkgCfg").path("travelInsuranceFareMsg").asText("");
        Matcher m = BookingConstants.INSURANCE_RATE_PATTERN.matcher(message);
        if (m.find()) {
            try {
                return round2(new BigDecimal(m.group(1)).multiply(BigDecimal.valueOf(passengerCount)));
            } catch (NumberFormatException e) {
                return BigDecimal.ZERO.setScale(2);
            }
        }
        return BigDecimal.ZERO.setScale(2);
    }

    /** {@code value * pct / 100} at scale 2, HALF_UP. */
    static BigDecimal percentOf(BigDecimal value, BigDecimal pct) {
        return value.multiply(pct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    /** Reads a numeric field (number or numeric text); missing, null or unparsable values are zero. */
    static BigDecimal num(JsonNode node, String field) {
        if (node == null) {
            return BigDecimal.ZERO;
        }
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return BigDecimal.ZERO;
        }
        String text = v.asText("").trim();
        if (text.isEmpty()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /** Scale 2, HALF_UP. */
    static BigDecimal round2(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }
}
