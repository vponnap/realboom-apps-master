package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RegisterDeviceTokenRequest {

    @NotNull(message = "{validation.deviceToken.platform.notNull}")
    private DomainEnums.DevicePlatform platform;

    @NotBlank(message = "{validation.deviceToken.token.notBlank}")
    private String token;
}
