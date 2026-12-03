package com.railcab.franchise.domain.legal;

import java.util.List;

/**
 * A legal profile as the caller sent it, before normalisation and validation: codes are free text here. {@code version} is the
 * version the caller read (null for the first save).
 */
public record LegalProfileDraft(String entityType, String legalName, String tradingName, String registrationNumber,
                                String registrationCountry, Boolean taxRegistered, List<TaxIdDraft> taxIds, List<AddressDraft> addresses,
                                Long version) {

    /** A tax id as sent. */
    public record TaxIdDraft(String type, String value) {
    }

    /** An address as sent. */
    public record AddressDraft(String kind, String line1, String line2, String city, String region, String postalCode, String country) {
    }
}
