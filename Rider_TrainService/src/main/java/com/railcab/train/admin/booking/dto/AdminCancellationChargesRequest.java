package com.railcab.train.admin.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Preview of the cancellation charges of a live booking.
 *
 * @param psgnToken six Y/N flags, one per passenger position
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Admin cancellation-charge preview request.")
public record AdminCancellationChargesRequest(
        @Schema(description = "Six Y/N flags, one per passenger position.", example = "YNNNNN")
        @NotBlank(message = "psgnToken is required")
        @Pattern(regexp = "^[YN]{6}$", message = "psgnToken must be exactly 6 characters of Y or N") String psgnToken) {
}
