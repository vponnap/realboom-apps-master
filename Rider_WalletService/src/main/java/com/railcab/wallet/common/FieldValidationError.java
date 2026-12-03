package com.railcab.wallet.common;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One field-level Bean Validation failure, returned as a list under {@code responseObject}.
 *
 * @param field   dotted path of the invalid field
 * @param message why it is invalid
 */
@Schema(description = "One field-level Bean Validation failure.")
public record FieldValidationError(@Schema(example = "amount") String field,
                                   @Schema(example = "must be a decimal with at most 2 decimals") String message) {
}
