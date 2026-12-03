package com.rider.rideservice.model;

/**
 * Rides the rider pays to the driver directly (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D12): {@code Cash} and {@code UPI}
 * (to the driver's own UPI id). The driver confirms the collection; no payment gateway is involved. A ride with no payment
 * method recorded is a cash ride (the booking default).
 */
public final class DirectCollection {

    private DirectCollection() {
    }

    /** True for a cash or UPI ride (or one with no method recorded), compared case-insensitively. */
    public static boolean isDirect(String paymentMethod) {
        return paymentMethod == null || paymentMethod.isBlank()
                || RideConstants.PAYMENT_METHOD_CASH.equalsIgnoreCase(paymentMethod.trim())
                || RideConstants.PAYMENT_METHOD_UPI.equalsIgnoreCase(paymentMethod.trim());
    }

    /** The channel stored on the ride, or null when it holds none or a value this version does not know. */
    public static CashCollectionChannel channelOf(String stored) {
        if (stored == null) {
            return null;
        }
        for (CashCollectionChannel channel : CashCollectionChannel.values()) {
            if (channel.name().equalsIgnoreCase(stored.trim())) {
                return channel;
            }
        }
        return null;
    }
}
