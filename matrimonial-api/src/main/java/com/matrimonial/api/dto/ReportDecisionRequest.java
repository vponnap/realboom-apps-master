package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReportDecisionRequest {

    @Size(max = 2000)
    private String notes;

    /** Only meaningful on action() (ACTIONED) - dismiss() never applies enforcement. Null/absent means NONE. */
    private DomainEnums.ReportEnforcementAction enforcementAction;
}
