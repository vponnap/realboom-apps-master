package com.matrimonial.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MatchingWeightsRequest {

    @NotNull
    @Min(0)
    private Double weightAge;

    @NotNull
    @Min(0)
    private Double weightLocation;

    @NotNull
    @Min(0)
    private Double weightCommunity;

    @NotNull
    @Min(0)
    private Double weightEducationProfession;

    @NotNull
    @Min(0)
    private Double weightHeight;

    @NotNull
    @Min(0)
    private Double weightMaritalStatus;

    @NotNull
    @Min(0)
    private Double weightIncome;

    @NotNull
    @Min(1)
    private Integer topN;

    @NotNull
    @Min(1)
    private Integer candidatePoolSize;
}
