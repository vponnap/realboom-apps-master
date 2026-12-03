package com.railcab.ims.ledger;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** §9.3 POST /v1/movements request body — the {@code Idempotency-Key} itself travels as a header, not here. */
public record PostMovementsRequest(
        @NotNull LocalDate effectiveDate,
        @NotBlank String reasonCode,
        String documentRef,
        @NotEmpty @Valid List<MovementLineRequest> lines) {
}
