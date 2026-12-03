package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

import com.matrimonial.api.domain.DomainEnums;

/** A state or city was added without the country or state it belongs to. */
public class PlatformConfigParentRequiredException extends ApiException {
    public PlatformConfigParentRequiredException(DomainEnums.ConfigCategory category) {
        super(HttpStatus.BAD_REQUEST, "PLATFORM_CONFIG_PARENT_REQUIRED", "A " + category.name().toLowerCase(java.util.Locale.ROOT) + " must be added under its parent");
    }
}
