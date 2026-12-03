package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreatePlatformConfigOptionRequest {

    @NotNull(message = "category is required")
    private DomainEnums.ConfigCategory category;

    @NotBlank(message = "value is required")
    @Size(max = 100)
    private String value;

    /** Required for a STATE (its country) and a CITY (its state); ignored for the other lists. */
    @Size(max = 100)
    private String parentValue;

    private int displayOrder;
}
