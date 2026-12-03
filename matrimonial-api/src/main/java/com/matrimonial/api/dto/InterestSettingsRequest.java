package com.matrimonial.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class InterestSettingsRequest {

    @NotNull
    @Min(1)
    private Integer resendCooldownDays;

    @NotNull
    @Min(0)
    private Integer freeDailyLimit;
}
