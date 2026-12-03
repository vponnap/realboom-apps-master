package com.railcab.config.setting.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.config.setting.model.ScopeType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body (requestObject) of {@code PUT /settings/{key}}. */
@Schema(description = "Set the value of a setting globally or for one city.")
public record SetSettingRequest(
        @NotNull @Schema(description = "GLOBAL or CITY") ScopeType scope,
        @Schema(description = "City code; required for CITY, must be empty for GLOBAL", example = "BLR") String cityCode,
        @NotNull @Schema(description = "New value: a string, number, boolean or (for JSON settings) an object/array",
                example = "45", type = "string") JsonNode value,
        @NotBlank @Size(max = 500) @Schema(description = "Why the change is made (audited)") String reason,
        @Schema(description = "Optional ISO-8601 instant in the future; the value takes effect then",
                example = "2026-11-01T00:00:00Z") String effectiveFrom) {
}
