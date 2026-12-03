package com.rider.rideservice.client;

import java.util.Optional;

/** Looks up a customer's own phone number, for the SMS and the confirmation call of an early-drop request. */
public interface CustomerPhoneClient {

    /**
     * @param customerId the customer whose phone is wanted
     * @return the phone, or empty when none is stored or the customer service is slow/unavailable. Never throws; the
     *         phone number is never logged.
     */
    Optional<String> findCustomerPhone(String customerId);
}
