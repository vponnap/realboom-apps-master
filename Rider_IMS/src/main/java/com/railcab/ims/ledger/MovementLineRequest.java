package com.railcab.ims.ledger;

import java.math.BigDecimal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record MovementLineRequest(
        @Valid @NotNull MovementEndpointRequest source,
        @Valid @NotNull MovementEndpointRequest dest,
        @NotNull @Positive BigDecimal quantity,
        BigDecimal unitCost,
        String currency) {
}
