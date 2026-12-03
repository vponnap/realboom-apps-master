package com.railcab.uam.util;

import com.railcab.uam.helper.LoginPolicy;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class LoginPolicyAttributeConverter extends AbstractJsonAttributeConverter<LoginPolicy> {
    public LoginPolicyAttributeConverter() {
        super(LoginPolicy.class);
    }
}
