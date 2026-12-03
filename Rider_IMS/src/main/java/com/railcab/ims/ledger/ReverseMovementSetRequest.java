package com.railcab.ims.ledger;

import jakarta.validation.constraints.NotBlank;

public record ReverseMovementSetRequest(@NotBlank String reason) {
}
