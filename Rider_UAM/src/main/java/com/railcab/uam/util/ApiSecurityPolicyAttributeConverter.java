package com.railcab.uam.util;

import com.railcab.uam.helper.ApiSecurityPolicy;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class ApiSecurityPolicyAttributeConverter extends AbstractJsonAttributeConverter<ApiSecurityPolicy> {
    public ApiSecurityPolicyAttributeConverter() {
        super(ApiSecurityPolicy.class);
    }
}
