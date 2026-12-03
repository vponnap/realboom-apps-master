package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReportRequest {

    @NotBlank(message = "{validation.reportRequest.reportedProfileId.notBlank}")
    private String reportedProfileId;

    @NotNull(message = "{validation.reportRequest.reason.notNull}")
    private DomainEnums.ReportReason reason;

    @Size(max = 2000)
    private String notes;
}
