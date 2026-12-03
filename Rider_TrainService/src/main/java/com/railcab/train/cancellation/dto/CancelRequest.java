package com.railcab.train.cancellation.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Cancel the passengers flagged Y in the token. */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Cancel request.")
public record CancelRequest(
        @Schema(description = "Six Y/N flags, one per passenger position.", example = "YNNNNN")
        @NotBlank(message = "psgnToken is required")
        @Pattern(regexp = "^[YN]{6}$", message = "psgnToken must be exactly 6 characters of Y or N") String psgnToken) {
}
