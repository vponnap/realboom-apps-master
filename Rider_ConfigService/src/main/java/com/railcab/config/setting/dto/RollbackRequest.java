package com.railcab.config.setting.dto;

import com.railcab.config.setting.model.ScopeType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body (requestObject) of {@code POST /settings/{key}/rollback}. Give exactly one of toVersion and historyId. */
@Schema(description = "Restore the value a scope had after a given version or history entry.")
public record RollbackRequest(
        @Schema(description = "Restore the state after this global version") Long toVersion,
        @Schema(description = "Restore the state after this history entry") Long historyId,
        @NotNull ScopeType scope,
        @Schema(description = "City code; required for CITY") String cityCode,
        @NotBlank @Size(max = 500) String reason) {
}
