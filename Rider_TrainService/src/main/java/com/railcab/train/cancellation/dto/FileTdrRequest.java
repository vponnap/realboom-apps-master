package com.railcab.train.cancellation.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** File a TDR (ticket deposit receipt) claim for the passengers flagged Y. */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "TDR filing request.")
public record FileTdrRequest(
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
        @Schema(description = "Free-text remarks for IRCTC.") @Size(max = 500) String remarks) {
}
