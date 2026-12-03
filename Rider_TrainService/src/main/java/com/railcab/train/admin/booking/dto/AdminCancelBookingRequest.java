package com.railcab.train.admin.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * An admin cancelling passengers of a booking on the customer's behalf.
 *
 * @param psgnToken six Y/N flags, one per passenger position
 * @param reason    why the admin cancels; stored on the cancellation row next to the admin's id
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Admin cancel request.")
public record AdminCancelBookingRequest(
        @Schema(description = "Six Y/N flags, one per passenger position.", example = "YNNNNN")
        @NotBlank(message = "psgnToken is required")
        @Pattern(regexp = "^[YN]{6}$", message = "psgnToken must be exactly 6 characters of Y or N") String psgnToken,
        @Schema(description = "Why the admin cancels (kept on the cancellation record).", example = "Customer called to cancel")
        @NotBlank(message = "reason is required")
        @Size(max = 500, message = "reason must be at most 500 characters") String reason) {
}
