package com.railcab.train.admin.commission.dto;

import com.railcab.train.admin.commission.AdminCommissionConstants;
import com.railcab.train.common.money.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Body of "create a class commission". Property names are those of the Aditya admin API.
 *
 * @param class_code        IRCTC class code, upper-cased on creation
 * @param commission_type   flat or percentage
 * @param commission_value  the percentage, for a {@code percentage} commission (non-negative; capped per class group).
 *                          Legacy: a {@code flat} commission sent with only this field is read as the amount in the
 *                          deployment's currency.
 * @param commission_amount the amount {@code {code, value}}, for a {@code flat} commission (non-negative; capped)
 * @param description       optional note
 */
public record CreateTrainClassCommissionRequest(
        @NotBlank @Size(max = 10) String class_code,
        @NotBlank @Pattern(regexp = AdminCommissionConstants.TYPE_PATTERN) String commission_type,
        @Schema(description = "Percentage, for a percentage commission") @DecimalMin("0") BigDecimal commission_value,
        @Schema(description = "Amount {code, value}, for a flat commission") Money commission_amount,
        @Size(max = 200) String description) {

    /** Normalises the class code. */
    public CreateTrainClassCommissionRequest {
        if (class_code != null) {
            class_code = class_code.trim().toUpperCase(Locale.ROOT);
        }
    }

    /** A percentage or a legacy flat request carrying only {@code commission_value}. */
    public CreateTrainClassCommissionRequest(String class_code, String commission_type, BigDecimal commission_value,
                                             String description) {
        this(class_code, commission_type, commission_value, null, description);
    }
}
