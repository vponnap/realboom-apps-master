package com.railcab.train.booking.persistence;

import com.railcab.train.common.money.AmountCurrency;

/**
 * Keeps every amount of a {@link TrainBooking} next to its currency before the row is stored (the
 * {@code <column>_currency} columns of V9 and their checks): an amount keeps the currency it already has, a new amount
 * gets {@code currency}, and an amount that is not set has none. Called by both the JPA and the MongoDB adapter.
 */
public final class TrainBookingCurrencies {

    private TrainBookingCurrencies() {
    }

    /**
     * Sets the currency of each booking amount (fares, charges, commission, GST, fees, total, paid and refund amounts).
     *
     * @param row      the row about to be stored
     * @param currency the currency for an amount that has none yet (ISO 4217)
     */
    public static void fill(TrainBooking row, String currency) {
        row.setTicketFareCurrency(AmountCurrency.pick(row.getTicketFare(), row.getTicketFareCurrency(), currency));
        row.setCateringChargeCurrency(AmountCurrency.pick(row.getCateringCharge(), row.getCateringChargeCurrency(), currency));
        row.setIrctcServiceChargeCurrency(AmountCurrency.pick(row.getIrctcServiceCharge(), row.getIrctcServiceChargeCurrency(), currency));
        row.setAgentServiceChargeCurrency(AmountCurrency.pick(row.getAgentServiceCharge(), row.getAgentServiceChargeCurrency(), currency));
        row.setOurServiceChargeCurrency(AmountCurrency.pick(row.getOurServiceCharge(), row.getOurServiceChargeCurrency(), currency));
        row.setPlatformCommissionCurrency(AmountCurrency.pick(row.getPlatformCommission(), row.getPlatformCommissionCurrency(), currency));
        row.setPlatformGstCurrency(AmountCurrency.pick(row.getPlatformGst(), row.getPlatformGstCurrency(), currency));
        row.setPaymentFeeCurrency(AmountCurrency.pick(row.getPaymentFee(), row.getPaymentFeeCurrency(), currency));
        row.setPaymentFeeGstCurrency(AmountCurrency.pick(row.getPaymentFeeGst(), row.getPaymentFeeGstCurrency(), currency));
        row.setTotalAmountCurrency(AmountCurrency.pick(row.getTotalAmount(), row.getTotalAmountCurrency(), currency));
        row.setPaidAmountCurrency(AmountCurrency.pick(row.getPaidAmount(), row.getPaidAmountCurrency(), currency));
        row.setRefundAmountCurrency(AmountCurrency.pick(row.getRefundAmount(), row.getRefundAmountCurrency(), currency));
        row.setRefundedAmountCurrency(AmountCurrency.pick(row.getRefundedAmount(), row.getRefundedAmountCurrency(), currency));
    }
}
