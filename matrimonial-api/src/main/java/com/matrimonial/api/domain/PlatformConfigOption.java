package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformConfigOption {
    private String id;

    @NotNull
    private DomainEnums.ConfigCategory category;

    @NotBlank
    @Size(max = 100)
    private String value;

    /** The option this one sits under (a state's country, a city's state); null for a list without a hierarchy. */
    @Size(max = 100)
    private String parentValue;

    private boolean active;

    private int displayOrder;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
