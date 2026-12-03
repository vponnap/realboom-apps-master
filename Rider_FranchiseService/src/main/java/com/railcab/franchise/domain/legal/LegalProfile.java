package com.railcab.franchise.domain.legal;

import java.time.Instant;
import java.util.List;

/**
 * A franchise's legal profile: the legal entity, its tax ids and its registered and operating addresses. Values are always
 * normalised and valid (see {@link LegalProfileRules}). {@code version}, {@code updatedAt} and {@code updatedBy} are null until the
 * profile is first saved.
 */
public record LegalProfile(LegalEntityType entityType, String legalName, String tradingName, String registrationNumber,
                           String registrationCountry, boolean taxRegistered, List<TaxId> taxIds, List<Address> addresses,
                           Long version, Instant updatedAt, String updatedBy) {

    public LegalProfile {
        taxIds = taxIds == null ? List.of() : List.copyOf(taxIds);
        addresses = addresses == null ? List.of() : List.copyOf(addresses);
    }

    /** What a franchise without a saved profile answers: everything empty, never a 404. */
    public static LegalProfile empty() {
        return new LegalProfile(null, null, null, null, null, false, List.of(), List.of(), null, null, null);
    }

    /** The same content with the saved version, time and author. */
    public LegalProfile withSaved(long savedVersion, Instant savedAt, String savedBy) {
        return new LegalProfile(entityType, legalName, tradingName, registrationNumber, registrationCountry, taxRegistered, taxIds,
                addresses, savedVersion, savedAt, savedBy);
    }

    /** One tax or registration id; a profile has at most one per type. */
    public record TaxId(TaxIdType type, String value) {
    }

    /** One address; a profile has at most one per kind. */
    public record Address(AddressKind kind, String line1, String line2, String city, String region, String postalCode, String country) {
    }
}
