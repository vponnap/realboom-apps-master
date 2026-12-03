package com.railcab.train.admin.commission.dto;

import com.railcab.train.admin.commission.AdminCommissionConstants;
import com.railcab.train.common.money.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Body of "update a class commission"; every field is optional and only the present ones change.
 *
 * @param commission_type   flat or percentage
 * @param commission_value  the percentage, for a percentage commission; legacy: for a flat one, read as the amount in
 *                          the deployment's currency
 * @param commission_amount the amount {@code {code, value}}, for a flat commission
 * @param description       note
 * @param reason            why the rule is being changed; recorded as the last change reason
 */
public record UpdateTrainClassCommissionRequest(
        @Pattern(regexp = AdminCommissionConstants.TYPE_PATTERN) String commission_type,
        @Schema(description = "Percentage, for a percentage commission") @DecimalMin("0") BigDecimal commission_value,
        @Schema(description = "Amount {code, value}, for a flat commission") Money commission_amount,
        @Size(max = 200) String description,
        @Size(max = 200) String reason) {

    /** Without {@code commission_amount} (a percentage, or a legacy flat value). */
    public UpdateTrainClassCommissionRequest(String commission_type, BigDecimal commission_value, String description,
                                             String reason) {
        this(commission_type, commission_value, null, description, reason);
    }
}
