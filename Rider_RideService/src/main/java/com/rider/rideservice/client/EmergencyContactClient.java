package com.rider.rideservice.client;

import com.rider.rideservice.client.dto.EmergencyContact;

import java.util.Optional;

/** Looks up a customer's emergency contact so an SOS can alert them immediately. */
public interface EmergencyContactClient {

    /**
     * @param customerId the customer whose contact is wanted
     * @return the contact, or empty if none is stored or the customer service is slow/unavailable.
     *         Never throws; the phone number is never logged.
     */
    Optional<EmergencyContact> findEmergencyContact(String customerId);
}
