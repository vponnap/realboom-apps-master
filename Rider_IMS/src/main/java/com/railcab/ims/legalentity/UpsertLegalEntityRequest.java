package com.railcab.ims.legalentity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpsertLegalEntityRequest(
        @NotBlank String code,
        @NotBlank String name,
        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 4217 currency code") String functionalCurrency,
        boolean allowNegativeStock) {
}
