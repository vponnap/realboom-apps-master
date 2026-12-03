package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** A manual credit top-up by Ops - the reason is mandatory because it is the only provenance the grant has. */
@Data
public class GrantCreditsRequest {

    @NotNull
    private DomainEnums.CreditType creditType;

    @NotNull
    @Min(1)
    @Max(1000)
    private Integer amount;

    @NotBlank
    @Size(max = 1000)
    private String reason;
}
