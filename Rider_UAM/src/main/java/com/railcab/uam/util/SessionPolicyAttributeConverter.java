package com.railcab.uam.util;

import com.railcab.uam.helper.SessionPolicy;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class SessionPolicyAttributeConverter extends AbstractJsonAttributeConverter<SessionPolicy> {
    public SessionPolicyAttributeConverter() {
        super(SessionPolicy.class);
    }
}
