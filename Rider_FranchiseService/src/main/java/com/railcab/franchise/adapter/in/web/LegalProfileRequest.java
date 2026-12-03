package com.railcab.franchise.adapter.in.web;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.franchise.domain.legal.LegalProfileDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.AddressDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.TaxIdDraft;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Payload of a legal profile save: the whole profile (tax ids and addresses are replaced as sets) and the version the caller read
 * (null for the first save). The read-only {@code updatedAt}/{@code updatedBy} of a profile sent back as read are ignored. The rules
 * are checked by the domain after normalisation, so they are not repeated here.
 */
@JsonIgnoreProperties({"updatedAt", "updatedBy"})
@Schema(description = "A franchise's legal profile to save.")
public record LegalProfileRequest(
        @Schema(example = "PRIVATE_COMPANY") String entityType,
        @Schema(example = "Acme Mobility Pvt Ltd") String legalName,
        @Schema(example = "Acme Rides") String tradingName,
        @Schema(example = "U12345KA2020PTC123456") String registrationNumber,
        @Schema(description = "ISO 3166 alpha-2", example = "IN") String registrationCountry,
        Boolean taxRegistered,
        List<TaxIdRequest> taxIds,
        List<AddressRequest> addresses,
        @Schema(description = "The version read; null for the first save.") Long version) {

    /** One tax or registration id. */
    public record TaxIdRequest(@Schema(example = "PAN") String type, @Schema(example = "ABCDE1234F") String value) {
    }

    /** One address. */
    public record AddressRequest(@Schema(example = "REGISTERED") String kind, String line1, String line2, String city, String region,
                                 String postalCode, @Schema(example = "IN") String country) {
    }

    LegalProfileDraft toDraft() {
        return new LegalProfileDraft(entityType, legalName, tradingName, registrationNumber, registrationCountry, taxRegistered,
                taxIds == null ? null : taxIds.stream().map(t -> t == null ? null : new TaxIdDraft(t.type(), t.value())).toList(),
                addresses == null ? null : addresses.stream().map(a -> a == null ? null
                        : new AddressDraft(a.kind(), a.line1(), a.line2(), a.city(), a.region(), a.postalCode(), a.country())).toList(),
                version);
    }
}
