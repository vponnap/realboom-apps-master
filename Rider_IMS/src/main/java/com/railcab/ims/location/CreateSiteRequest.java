package com.railcab.ims.location;

import jakarta.validation.constraints.NotBlank;

public record CreateSiteRequest(@NotBlank String code, @NotBlank String name, String legalEntityId, String timezone) {
}
