package com.railcab.uam.util;

import com.railcab.uam.helper.PasswordPolicy;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class PasswordPolicyAttributeConverter extends AbstractJsonAttributeConverter<PasswordPolicy> {
    public PasswordPolicyAttributeConverter() {
        super(PasswordPolicy.class);
    }
}
