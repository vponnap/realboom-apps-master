package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateLanguageRequest {

    @NotNull(message = "preferredLanguage is required")
    private DomainEnums.Language preferredLanguage;
}
