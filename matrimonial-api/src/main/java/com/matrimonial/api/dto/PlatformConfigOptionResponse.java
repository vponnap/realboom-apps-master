package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformConfigOptionResponse {
    private String id;
    private DomainEnums.ConfigCategory category;
    private String value;
    private String parentValue;
    private boolean active;
    private int displayOrder;
}
