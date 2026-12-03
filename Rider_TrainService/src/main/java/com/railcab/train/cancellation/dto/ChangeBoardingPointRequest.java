package com.railcab.train.cancellation.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Change the boarding station of a booked ticket. */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Boarding point change request.")
public record ChangeBoardingPointRequest(
        @Schema(description = "Station code of the new boarding point.", example = "NDLS")
        @NotBlank(message = "boardingStation is required")
        @Pattern(regexp = "^[A-Za-z0-9]{1,10}$", message = "boardingStation must be a station code") String boardingStation) {
}
