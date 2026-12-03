package com.rider.rideservice.model;

/**
 * How the driver of a direct-collection ride (cash or UPI, see {@link DirectCollection}) collected the fare: notes and coins, or
 * the rider paying the driver's own UPI id (QR code on the driver app, {@code upi://pay} link on the customer app). Stored on the
 * ride, sent to the ledger as the sale's {@code payment.channel} and to Rider_PaymentService as the collection's method.
 */
public enum CashCollectionChannel {
    CASH,
    UPI
}
