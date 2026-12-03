package com.matrimonial.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class BoostSettingsRequest {

    @NotNull
    @Min(1)
    private Integer durationHours;
}
