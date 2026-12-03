package com.railcab.train.cancellation.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Opt for alternate trains under the Vikalp scheme. */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Vikalp opt-in request.")
public record OptVikalpRequest(
        @Schema(description = "Indices of the chosen trains from the Vikalp train list, joined by #.", example = "0#1#2")
        @NotBlank(message = "token is required")
        @Pattern(regexp = "^\\d+(#\\d+)*$", message = "token must be digits separated by #, e.g. 0#1#2") String token,
        @Schema(description = "1 when special trains are included, otherwise 0.", example = "0")
        @NotBlank(message = "specialTrainFlag is required")
        @Pattern(regexp = "^[01]$", message = "specialTrainFlag must be 0 or 1") String specialTrainFlag) {
}
