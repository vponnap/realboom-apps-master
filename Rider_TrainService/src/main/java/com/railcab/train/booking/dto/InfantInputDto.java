package com.railcab.train.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * An infant travelling on a parent's ticket (no berth).
 *
 * @param infantSerialNumber position in the list, defaults to the index
 * @param name               infant's name
 * @param gender             M, F or T
 * @param age                age in years (0 to 4)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InfantInputDto(
        @Min(1) @Max(2) Integer infantSerialNumber,
        @NotBlank @Size(max = 50) String name,
        @NotBlank @Pattern(regexp = "^[MFTmft]$", message = "gender must be M, F or T") String gender,
        @NotNull @Min(0) @Max(4) Integer age) {
}
