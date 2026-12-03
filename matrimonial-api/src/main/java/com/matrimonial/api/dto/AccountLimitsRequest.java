package com.matrimonial.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AccountLimitsRequest {

    @NotNull
    @Min(1)
    private Integer phoneOtpExpiryMinutes;

    @NotNull
    @Min(1)
    private Long maxPhotoSizeBytes;

    @NotNull
    @Min(1)
    private Integer maxPhotosPerProfile;

    @NotNull
    @Min(1)
    private Integer maxProfilesPerDigestRun;
}
