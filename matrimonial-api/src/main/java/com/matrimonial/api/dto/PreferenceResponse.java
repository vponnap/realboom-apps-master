package com.matrimonial.api.dto;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreferenceResponse {
    private Integer minAge;
    private Integer maxAge;
    private List<String> preferredCommunities;
    private List<String> preferredLocations;
    private List<String> preferredEducation;
    private List<String> preferredProfessions;
    private List<DomainEnums.Diet> preferredDiets;
    private Integer minHeightCm;
    private Integer maxHeightCm;
    private List<DomainEnums.MaritalStatus> preferredMaritalStatuses;
    private Money minAnnualIncome;
    private Money maxAnnualIncome;
}
