package com.railcab.uam.dto;

import jakarta.validation.constraints.NotBlank;

public record ProviderRefreshRequest(
        String providerType,
        @NotBlank String refreshToken
) {
    public ProviderRefreshRequest(@NotBlank String refreshToken) {
        this(null, refreshToken);
    }
}
