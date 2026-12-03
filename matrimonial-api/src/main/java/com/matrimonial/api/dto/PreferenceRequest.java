package com.matrimonial.api.dto;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.util.MoneyBounds;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.util.List;

@Data
public class PreferenceRequest {

    @NotNull(message = "{validation.preferenceRequest.minAge.notNull}")
    @Min(value = 18, message = "{validation.preferenceRequest.minAge.min}")
    private Integer minAge;

    @NotNull(message = "{validation.preferenceRequest.maxAge.notNull}")
    @Min(value = 18, message = "{validation.preferenceRequest.maxAge.min}")
    private Integer maxAge;

    private List<String> preferredCommunities;
    private List<String> preferredLocations;
    private List<String> preferredEducation;
    private List<String> preferredProfessions;
    private List<DomainEnums.Diet> preferredDiets;

    @Min(value = 50, message = "{validation.preferenceRequest.minHeightCm.min}")
    private Integer minHeightCm;

    @Min(value = 50, message = "{validation.preferenceRequest.maxHeightCm.min}")
    private Integer maxHeightCm;

    private List<DomainEnums.MaritalStatus> preferredMaritalStatuses;

    @MoneyBounds(min = "0", message = "{validation.preferenceRequest.minAnnualIncome.positiveOrZero}")
    private Money minAnnualIncome;

    @MoneyBounds(min = "0", message = "{validation.preferenceRequest.maxAnnualIncome.positiveOrZero}")
    private Money maxAnnualIncome;
}
