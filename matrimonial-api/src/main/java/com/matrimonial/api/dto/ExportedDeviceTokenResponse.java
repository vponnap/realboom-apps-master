package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/** The raw push token itself is deliberately omitted - it's a delivery credential, not user data. */
@Data
@Builder
public class ExportedDeviceTokenResponse {
    private DomainEnums.DevicePlatform platform;
    private Instant registeredAt;
}
