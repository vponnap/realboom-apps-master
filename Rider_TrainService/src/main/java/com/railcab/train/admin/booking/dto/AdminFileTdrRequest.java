package com.railcab.train.admin.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * An admin filing a TDR on the customer's behalf. Same IRCTC fields as the customer's request plus the
 * admin's reason.
 *
 * @param psgnToken six Y/N flags, one per passenger position
 * @param rsnIndex  index of the TDR reason from the TDR details reason list
 * @param eftFlag   electronic fund transfer flag
 * @param eftAmount EFT amount
 * @param eftNumber EFT reference number
 * @param eftDate   EFT date; non-digits are stripped
 * @param remarks   free-text remarks for IRCTC
 * @param reason    why the admin files it; stored on the TDR record next to the admin's id
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Admin TDR filing request.")
public record AdminFileTdrRequest(
        @Schema(description = "Six Y/N flags, one per passenger position.", example = "YNNNNN")
        @NotBlank(message = "psgnToken is required")
        @Pattern(regexp = "^[YN]{6}$", message = "psgnToken must be exactly 6 characters of Y or N") String psgnToken,
        @Schema(description = "Index of the TDR reason from the TDR details reason list.", example = "3")
        @NotBlank(message = "rsnIndex is required")
        @Pattern(regexp = "^\\d{1,3}$", message = "rsnIndex must be a number") String rsnIndex,
        @Schema(description = "Electronic fund transfer flag.") @Size(max = 5) String eftFlag,
        @Schema(description = "EFT amount.") @Size(max = 20) String eftAmount,
        @Schema(description = "EFT reference number.") @Size(max = 40) String eftNumber,
        @Schema(description = "EFT date; non-digits are stripped.") @Size(max = 20) String eftDate,
        @Schema(description = "Free-text remarks for IRCTC.") @Size(max = 500) String remarks,
        @Schema(description = "Why the admin files the TDR (kept on the TDR record).", example = "Train cancelled, customer unreachable")
        @NotBlank(message = "reason is required")
        @Size(max = 500, message = "reason must be at most 500 characters") String reason) {
}
