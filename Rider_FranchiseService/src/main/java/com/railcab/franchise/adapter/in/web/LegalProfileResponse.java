package com.railcab.franchise.adapter.in.web;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.railcab.franchise.domain.legal.LegalProfile;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A franchise's legal profile as answered by GET and PUT. Every field is always present (null or empty when nothing is saved
 * yet), so the shared web component can rely on the shape. {@code updatedAt} is an ISO-8601 instant.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(description = "A franchise's legal entity, tax ids and addresses.")
public record LegalProfileResponse(String entityType, String legalName, String tradingName, String registrationNumber,
                                   String registrationCountry, boolean taxRegistered, List<TaxIdResponse> taxIds,
                                   List<AddressResponse> addresses, Long version, String updatedAt, String updatedBy) {

    /** One tax or registration id. */
    public record TaxIdResponse(String type, String value) {
    }

    /** One address. */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record AddressResponse(String kind, String line1, String line2, String city, String region, String postalCode, String country) {
    }

    static LegalProfileResponse of(LegalProfile p) {
        return new LegalProfileResponse(p.entityType() == null ? null : p.entityType().name(), p.legalName(), p.tradingName(),
                p.registrationNumber(), p.registrationCountry(), p.taxRegistered(),
                p.taxIds().stream().map(t -> new TaxIdResponse(t.type().name(), t.value())).toList(),
                p.addresses().stream().map(a -> new AddressResponse(a.kind().name(), a.line1(), a.line2(), a.city(), a.region(),
                        a.postalCode(), a.country())).toList(),
                p.version(), p.updatedAt() == null ? null : p.updatedAt().toString(), p.updatedBy());
    }
}
