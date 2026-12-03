package com.matrimonial.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RateLimitSettingsRequest {

    @NotNull
    @Min(1)
    private Integer registerIpCapacity;

    @NotNull
    @Min(1)
    private Integer registerIpWindowMinutes;

    @NotNull
    @Min(1)
    private Integer registerEmailCapacity;

    @NotNull
    @Min(1)
    private Integer registerEmailWindowMinutes;

    @NotNull
    @Min(1)
    private Integer loginIpCapacity;

    @NotNull
    @Min(1)
    private Integer loginIpWindowMinutes;

    @NotNull
    @Min(1)
    private Integer loginEmailCapacity;

    @NotNull
    @Min(1)
    private Integer loginEmailWindowMinutes;

    @NotNull
    @Min(1)
    private Integer phoneOtpCapacity;

    @NotNull
    @Min(1)
    private Integer phoneOtpWindowMinutes;
}
